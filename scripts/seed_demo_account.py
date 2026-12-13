"""
Tạo tài khoản demo Premium với dữ liệu thu chi 1 năm — dùng để test / demo giao diện.

Nhân vật: Ngọc Anh, nhân viên văn phòng, sống một mình ở phòng trọ, đi xe máy.

Chạy (backend phải bật PAYMENT_SIMULATE=true để nâng cấp Premium không qua payOS):
    python scripts/seed_demo_account.py                       # http://localhost:8080
    python scripts/seed_demo_account.py http://localhost:8080 --email ten@demo.test

Mật khẩu: lấy từ biến môi trường DEMO_PASSWORD; nếu không có sẽ tự sinh ngẫu nhiên và
ghi vào scripts/demo-account.local.txt (đã gitignore). Không dùng script này trên production.
Chỉ dùng thư viện chuẩn của Python.
"""
import argparse
import datetime as dt
import json
import os
import random
import secrets
import sys
import urllib.error
import urllib.request

TODAY = dt.date.today()
START = TODAY - dt.timedelta(days=365)
rng = random.Random(20261213)  # cố định → chạy lại ra cùng bộ dữ liệu


class Api:
    def __init__(self, base):
        self.base = base.rstrip('/')
        self.token = None
        self.count = 0

    def call(self, method, path, body=None, ok=(200, 201, 204)):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method)
        req.add_header('Content-Type', 'application/json')
        if self.token:
            req.add_header('Authorization', 'Bearer ' + self.token)
        try:
            with urllib.request.urlopen(req, timeout=30) as r:
                raw = r.read()
                status = r.status
        except urllib.error.HTTPError as e:
            raw, status = e.read(), e.code
        self.count += 1
        res = json.loads(raw) if raw else None
        if status not in ok:
            raise RuntimeError(f'{method} {path} -> {status}: {res}')
        return res


def money(lo, hi, step=1000):
    return rng.randrange(lo // step, hi // step + 1) * step


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('base', nargs='?', default='http://localhost:8080')
    ap.add_argument('--email', default='ngocanh.demo@lazier.test')
    args = ap.parse_args()

    password = os.environ.get('DEMO_PASSWORD') or (secrets.token_urlsafe(10) + 'a1A!')
    api = Api(args.base)

    # ── 1. Đăng ký + nâng cấp Premium (thanh toán giả lập) ──────────────────────
    try:
        auth = api.call('POST', '/api/auth/register',
                        {'email': args.email, 'password': password, 'firstName': 'Ngọc Anh'})
    except RuntimeError as e:
        sys.exit(f'Không đăng ký được (email đã tồn tại?): {e}')
    api.token = auth['token']
    link = api.call('POST', '/api/payments/create-link', {'planId': 'PREMIUM'})
    if '/payment/simulate' not in link.get('checkoutUrl', ''):
        sys.exit('Backend chưa bật PAYMENT_SIMULATE=true — không nâng cấp Premium được.')
    api.call('POST', f"/api/payments/simulate/{link['orderCode']}/confirm")
    api.token = api.call('POST', '/api/auth/refresh', {'refreshToken': auth['refreshToken']})['token']

    if not os.environ.get('DEMO_PASSWORD'):
        out = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'demo-account.local.txt')
        with open(out, 'a', encoding='utf-8') as f:
            f.write(f'{args.base}\t{args.email}\t{password}\n')

    # ── 2. Nguồn tiền ──────────────────────────────────────────────────────────
    cash = next(w for w in api.call('GET', '/api/wallets/active') if w['type'] == 'NORMAL')['id']
    def wallet(body):
        return api.call('POST', '/api/wallets', body)['id']
    bank = wallet({'name': 'Vietcombank', 'type': 'NORMAL', 'icon': 'landmark', 'color': '#16a34a'})
    momo = wallet({'name': 'MoMo', 'type': 'NORMAL', 'icon': 'smartphone', 'color': '#db2777'})
    card = wallet({'name': 'Thẻ tín dụng TPBank', 'type': 'DEBT', 'subtype': 'CREDIT_CARD',
                   'icon': 'credit-card', 'color': '#7c3aed', 'creditLimit': 20_000_000, 'billingDate': 20})

    # ── 3. Danh mục (cha → con), có ngân sách tháng ────────────────────────────
    def cat(name, icon, color, type_='EXPENSE', parent=None, budget=None):
        body = {'name': name, 'type': type_, 'icon': icon, 'color': color}
        if parent:
            body['parentCategoryId'] = parent
        if budget:
            body['monthlyBudget'] = budget
        return api.call('POST', '/api/categories', body)['id']

    C = {}
    C['luong'] = cat('Lương', 'briefcase', '#16a34a', 'INCOME')
    C['thuong'] = cat('Thưởng', 'gift', '#f59e0b', 'INCOME')
    C['freelance'] = cat('Freelance thiết kế', 'palette', '#0ea5e9', 'INCOME')
    C['dauky'] = cat('Số dư đầu kỳ', 'piggy-bank', '#64748b', 'INCOME')

    an = C['an'] = cat('Ăn uống', 'utensils', '#f97316', budget=4_000_000)
    C['ansang'] = cat('Ăn sáng', 'coffee', '#fb923c', parent=an)
    C['antrua'] = cat('Cơm trưa văn phòng', 'soup', '#ea580c', parent=an)
    C['dicho'] = cat('Đi chợ, siêu thị', 'shopping-basket', '#f59e0b', parent=an)
    C['cafe'] = cat('Cà phê, trà sữa', 'cup-soda', '#a16207', parent=an)
    C['anngoai'] = cat('Ăn ngoài cuối tuần', 'pizza', '#dc2626', parent=an)

    nha = C['nha'] = cat('Nhà trọ', 'house', '#0891b2', budget=4_300_000)
    C['tientro'] = cat('Tiền phòng', 'key-round', '#0e7490', parent=nha)
    C['diennuoc'] = cat('Điện nước', 'zap', '#06b6d4', parent=nha)
    C['internet'] = cat('Internet, điện thoại', 'wifi', '#22d3ee', parent=nha)

    xe = C['xe'] = cat('Xe máy, đi lại', 'bike', '#2563eb', budget=1_000_000)
    C['xang'] = cat('Xăng', 'fuel', '#1d4ed8', parent=xe)
    C['guixe'] = cat('Gửi xe', 'circle-parking', '#3b82f6', parent=xe)
    C['baoduong'] = cat('Bảo dưỡng, sửa xe', 'wrench', '#60a5fa', parent=xe)
    C['grab'] = cat('Grab ngày mưa', 'car-taxi-front', '#93c5fd', parent=xe)

    ms = C['muasam'] = cat('Mua sắm', 'shopping-bag', '#db2777', budget=1_500_000)
    C['quanao'] = cat('Quần áo, giày dép', 'shirt', '#ec4899', parent=ms)
    C['mypham'] = cat('Mỹ phẩm, skincare', 'sparkles', '#f472b6', parent=ms)
    C['giadung'] = cat('Đồ dùng phòng trọ', 'lamp', '#be185d', parent=ms)

    C['suckhoe'] = cat('Sức khỏe', 'heart-pulse', '#ef4444', budget=600_000)
    C['giaitri'] = cat('Giải trí, du lịch', 'plane', '#8b5cf6', budget=800_000)
    C['giadinh'] = cat('Gửi về gia đình', 'heart-handshake', '#e11d48')
    tk = C['tietkiem'] = cat('Tiết kiệm', 'piggy-bank', '#22c55e')
    C['khancap'] = cat('Quỹ khẩn cấp', 'shield', '#15803d', parent=tk)
    C['laptop'] = cat('Mua laptop mới', 'laptop', '#4d7c0f', parent=tk)
    C['phuquoc'] = cat('Du lịch Phú Quốc', 'palmtree', '#65a30d', parent=tk)

    # ── 4. Sinh giao dịch theo từng ngày (giữ số dư ví ≥ 0) ─────────────────────
    bal = {cash: 0, bank: 0, momo: 0}
    card_spent = {}  # (năm, tháng) → tổng chi thẻ

    def tx(day, type_, amount, wallet_id, note, category=None):
        body = {'type': type_, 'amount': amount, 'note': note,
                'transactionDate': day.isoformat(), 'walletId': wallet_id}
        if category:
            body['categoryId'] = category
        api.call('POST', '/api/transactions', body)

    def transfer(day, src, dst, amount, note):
        api.call('POST', '/api/transactions', {'type': 'TRANSFER', 'amount': amount, 'note': note,
                                              'transactionDate': day.isoformat(),
                                              'walletId': src, 'targetWalletId': dst})
        if src in bal:
            bal[src] -= amount
        if dst in bal:
            bal[dst] += amount

    def income(day, amount, wallet_id, note, category):
        tx(day, 'INCOME', amount, wallet_id, note, category)
        bal[wallet_id] += amount

    def spend(day, amount, wallet_id, note, category):
        if wallet_id == card:
            key = (day.year, day.month)
            card_spent[key] = card_spent.get(key, 0) + amount
        elif bal[wallet_id] < amount:
            # ví hết tiền → chuyển từ ngân hàng sang trước (rút tiền / nạp ví)
            top = max(1_000_000, ((amount - bal[wallet_id]) // 500_000 + 1) * 500_000)
            if bal[bank] < top:
                return  # cuối tháng cạn tiền → bỏ qua khoản chi này
            transfer(day, bank, wallet_id, top, 'Rút tiền mặt' if wallet_id == cash else 'Nạp ví MoMo')
        tx(day, 'EXPENSE', amount, wallet_id, note, category)
        if wallet_id in bal:
            bal[wallet_id] -= amount

    income(START, 9_500_000, bank, 'Số dư tài khoản khi bắt đầu dùng app', C['dauky'])
    income(START, 1_200_000, cash, 'Tiền mặt trong ví', C['dauky'])
    income(START, 350_000, momo, 'Số dư MoMo', C['dauky'])

    salary = 14_500_000
    day = START + dt.timedelta(days=1)
    while day <= TODAY:
        d, wd, m = day.day, day.weekday(), day.month
        if m == 1 and d == 1 and day.year > START.year:
            salary = 15_800_000  # tăng lương đầu năm
        # Thu nhập
        if d == 5:
            income(day, salary, bank, f'Lương tháng {(m - 2) % 12 + 1}', C['luong'])
        if day == dt.date(2026, 2, 10):
            income(day, 14_000_000, bank, 'Thưởng Tết', C['thuong'])
        if d == 18 and rng.random() < 0.4:
            income(day, money(1_200_000, 3_500_000, 100_000), momo, 'Thiết kế banner cho khách', C['freelance'])
        # Cố định hàng tháng
        if d == 5:
            spend(day, 3_200_000, bank, 'Tiền phòng trọ', C['tientro'])
            spend(day, 1_500_000, bank, 'Gửi mẹ', C['giadinh'])
        if d == 6:
            summer = m in (5, 6, 7, 8)
            spend(day, money(420_000, 520_000) + (180_000 if summer else 0), bank, 'Điện nước tháng trước', C['diennuoc'])
            spend(day, 165_000, bank, 'Internet phòng trọ', C['internet'])
            spend(day, 120_000, cash, 'Vé gửi xe tháng', C['guixe'])
            for k, amt, note in (('khancap', 1_000_000, 'Để dành quỹ khẩn cấp'),
                                 ('laptop', 800_000, 'Góp tiền mua laptop'),
                                 ('phuquoc', 500_000, 'Góp quỹ đi Phú Quốc')):
                spend(day, amt, bank, note, C[k])
        if d == 10:
            spend(day, 100_000, momo, 'Nạp tiền điện thoại', C['internet'])
            spend(day, 79_000, card, 'Spotify', C['giaitri'])
        if d == 22:  # trả thẻ tín dụng kỳ trước
            prev = (day.year, m - 1) if m > 1 else (day.year - 1, 12)
            owed = card_spent.pop(prev, 0)
            if owed:
                transfer(day, bank, card, owed, 'Thanh toán thẻ tín dụng')
        # Hằng ngày
        if wd < 5:
            if rng.random() < 0.85:
                spend(day, money(25_000, 40_000), cash, rng.choice(['Bánh mì', 'Xôi', 'Phở', 'Bún bò']), C['ansang'])
            spend(day, money(40_000, 60_000), rng.choice([cash, momo]), 'Cơm trưa', C['antrua'])
            if rng.random() < 0.35:
                spend(day, money(35_000, 65_000), momo, rng.choice(['Highlands', 'Phúc Long', 'Trà sữa', 'Cà phê muối']), C['cafe'])
            if rng.random() < 0.06:
                spend(day, money(45_000, 90_000), momo, 'Grab về nhà (mưa)', C['grab'])
        else:
            if wd == 6:
                spend(day, money(180_000, 350_000), rng.choice([cash, momo]), 'Đi chợ cả tuần', C['dicho'])
            if rng.random() < 0.5:
                spend(day, money(150_000, 320_000), momo, rng.choice(['Lẩu với bạn', 'Nướng cuối tuần', 'Bún chả', 'Sushi']), C['anngoai'])
            if rng.random() < 0.4:
                spend(day, money(40_000, 70_000), momo, 'Cà phê cuối tuần', C['cafe'])
        if day.toordinal() % 6 == 0:
            spend(day, money(65_000, 85_000), cash, 'Đổ xăng', C['xang'])
        # Thỉnh thoảng
        if d == 15 and m % 3 == 0:
            spend(day, money(250_000, 480_000), cash, 'Bảo dưỡng xe, thay nhớt', C['baoduong'])
        if day == dt.date(2026, 7, 16):
            spend(day, 690_000, cash, 'Thay lốp sau', C['baoduong'])
        if d in (12, 26) and rng.random() < 0.55:
            spend(day, money(180_000, 750_000), card, rng.choice(['Áo sơ mi đi làm', 'Váy', 'Giày búp bê', 'Quần tây']), C['quanao'])
        if d == 20:
            spend(day, money(250_000, 650_000), card, rng.choice(['Kem chống nắng', 'Serum', 'Sữa rửa mặt + toner', 'Son']), C['mypham'])
        if d == 8 and rng.random() < 0.5:
            spend(day, money(90_000, 400_000), card, rng.choice(['Móc treo đồ', 'Đèn bàn', 'Hộp đựng đồ', 'Ga giường']), C['giadung'])
        if d == 25 and rng.random() < 0.3:
            spend(day, money(120_000, 450_000), cash, rng.choice(['Thuốc cảm', 'Khám răng', 'Vitamin']), C['suckhoe'])
        if wd == 5 and rng.random() < 0.15:
            spend(day, money(110_000, 220_000), momo, 'Xem phim', C['giaitri'])
        if day == dt.date(2026, 2, 13):
            spend(day, 2_800_000, bank, 'Lì xì, quà Tết về quê', C['giadinh'])
            spend(day, 900_000, bank, 'Vé xe về quê ăn Tết', C['xe'])
        if day == dt.date(2026, 4, 30):
            spend(day, 2_600_000, card, 'Du lịch Đà Lạt 3 ngày', C['giaitri'])
        if day == dt.date(2026, 9, 2):
            spend(day, 1_400_000, card, 'Vũng Tàu dịp 2/9', C['giaitri'])
        day += dt.timedelta(days=1)

    # ── 5. Mục tiêu (ghim 2 cái lên trang chủ) ─────────────────────────────────
    api.call('POST', '/api/goals', {'categoryId': C['laptop'], 'name': 'Laptop mới cho việc freelance',
                                   'targetAmount': 18_000_000, 'startDate': START.isoformat(),
                                   'deadline': (TODAY + dt.timedelta(days=200)).isoformat(),
                                   'chartType': 'SLOTH', 'pinned': True})
    api.call('POST', '/api/goals', {'categoryId': C['khancap'], 'name': 'Quỹ khẩn cấp 3 tháng lương',
                                   'targetAmount': 45_000_000, 'startDate': START.isoformat(),
                                   'chartType': 'RING', 'pinned': True})
    api.call('POST', '/api/goals', {'categoryId': C['phuquoc'], 'targetAmount': 7_000_000,
                                   'startDate': START.isoformat(),
                                   'deadline': (TODAY + dt.timedelta(days=120)).isoformat(),
                                   'chartType': 'RING', 'pinned': False})

    # ── 6. Đồ dùng gia đình (Premium) ──────────────────────────────────────────
    def item(name, brand, category, price, bought_days_ago, expiry_in_days, qty, unit, status=None, review=None):
        body = {'name': name, 'brand': brand, 'category': category, 'price': price,
                'purchaseDate': (TODAY - dt.timedelta(days=bought_days_ago)).isoformat(),
                'quantity': qty, 'unit': unit, 'notifyBeforeDays': 7, 'linkToTransaction': False}
        if expiry_in_days is not None:
            body['expiryDate'] = (TODAY + dt.timedelta(days=expiry_in_days)).isoformat()
        it = api.call('POST', '/api/household', body)
        if status:
            api.call('PATCH', f"/api/household/{it['id']}/status?status={status}")
        if review:
            api.call('POST', f"/api/household/{it['id']}/review", review)

    item('Sữa rửa mặt Cerave', 'CeraVe', 'SKINCARE', 345_000, 40, 300, 236, 'ml')
    item('Kem chống nắng', 'La Roche-Posay', 'SKINCARE', 459_000, 60, 5, 50, 'ml')
    item('Toner hoa cúc', 'Kiehl\'s', 'SKINCARE', 620_000, 150, None, 250, 'ml', 'FINISHED',
         {'rating': 5, 'reviewText': 'Dịu da, mùa hanh khô dùng rất hợp', 'wouldBuyAgain': True})
    item('Nước giặt', 'Omo Matic', 'HOUSECARE', 189_000, 25, None, 3.6, 'kg')
    item('Nước rửa chén', 'Sunlight', 'HOUSECARE', 42_000, 70, None, 750, 'ml', 'NEED_RESTOCK')
    item('Dầu gội', 'Dove', 'SKINCARE', 155_000, 120, None, 640, 'g', 'FINISHED',
         {'rating': 3, 'reviewText': 'Thơm nhưng tóc hơi bết', 'wouldBuyAgain': False})
    item('Gạo ST25', 'Ông Cua', 'FOOD', 210_000, 18, 160, 5, 'kg')
    item('Mì ly', 'Modern', 'FOOD', 98_000, 30, 2, 12, 'ly')
    item('Sữa chua uống', 'Vinamilk', 'FOOD', 32_000, 4, -1, 4, 'chai')
    item('Áo khoác chống nắng', 'Uniqlo', 'CLOTHES', 490_000, 200, None, 1, 'cái', 'FINISHED',
         {'rating': 4, 'reviewText': 'Mỏng nhẹ, chạy xe trưa nắng đỡ hẳn', 'wouldBuyAgain': True})

    print(f'Xong: {api.count} lệnh gọi API cho {args.email} (Premium).')
    print('Số dư cuối:', {'Tiền mặt': bal[cash], 'Vietcombank': bal[bank], 'MoMo': bal[momo]})
    if not os.environ.get('DEMO_PASSWORD'):
        print('Mật khẩu đã ghi vào scripts/demo-account.local.txt')


if __name__ == '__main__':
    main()
