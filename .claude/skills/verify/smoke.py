#!/usr/bin/env python3
"""Đi hết luồng bán vé trên app do verify.sh up dựng. In kết quả thật từng bước; có bước sai thì exit 1.
Gọi qua: verify.sh smoke"""
import hashlib
import hmac
import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid
from concurrent.futures import ThreadPoolExecutor
from decimal import ROUND_HALF_UP, Decimal

BASE, SHOWTIME, LOG = sys.argv[1], int(sys.argv[2]), sys.argv[3]
VNPAY_SECRET = b'verify-only'  # VNPAY_HASH_SECRET giả trong verify.sh
failed = 0


def call(method, path, token=None, body=None):
    """Trả về (HTTP status, JSON)."""
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(BASE + '/api/v1' + path, data, headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            return response.status, json.loads(response.read() or b'{}')
    except urllib.error.HTTPError as error:
        return error.code, json.loads(error.read() or b'{}')


def check(name, ok, evidence):
    global failed
    failed += not ok
    print(f"  {'✓' if ok else '✗'} {name}: {evidence}")


def blocked(name, expected, response):
    check(name, response[0] == expected, f'HTTP {response[0]}')


def rejected(name, code, response):
    status, body = response
    check(name, status >= 400 and body.get('code') == code, f"HTTP {status} {body.get('code')}")


def finish():
    print('Log')
    with open(LOG, encoding='utf-8', errors='replace') as log:
        errors = [line.strip()[:300] for line in log if re.search(r' -?ERROR ', line)]
    check('App không ghi ERROR nào', not errors, errors[:3] or 'sạch')
    print(f'\n{failed} bước sai.' if failed else '\nMọi bước đều đúng.')
    sys.exit(1 if failed else 0)


def need(name, response):
    """Bước mà các bước sau phụ thuộc vào: hỏng thì dừng luôn."""
    status, body = response
    if status != 200:
        check(name, False, f"HTTP {status} {body.get('code')} {body.get('message')}")
        finish()
    return body['data']


def login(name):
    account = {'email': name + '@verify.test', 'password': 'verify-123'}
    return need('Đăng nhập ' + name, call('POST', '/auth/login', body=account))['accessToken']


def seats():
    return {s['seatId']: s for s in need('Xem sơ đồ ghế', call('GET', f'/public/seats?showtimeId={SHOWTIME}'))}


def hold(token, seat):
    return call('POST', '/seats/pre-lock', token, {'showtimeId': SHOWTIME, 'seatIds': [seat]})


def vnpay_callback(params, secret):
    """Giả làm VNPay gọi về, ký bằng secret đưa vào."""
    query = urllib.parse.urlencode(sorted(params.items()))
    sign = hmac.new(secret, query.encode(), hashlib.sha512).hexdigest()
    return call('GET', f'/public/vnpay/ipn?{query}&vnp_SecureHash={sign}')[1]['RspCode']


customer_a, customer_b, staff = login('khach-a'), login('khach-b'), login('nhan-vien')
free = [i for i, s in seats().items() if s['occupancyStatus'] == 'AVAILABLE' and s['status'] == 'ACTIVE' and s['price']]
online, counter = free[0], free[5]

print('Phân quyền')
blocked('Chưa đăng nhập thì không vào được API nhân viên', 401, call('GET', '/staff/refunds'))
blocked('Khách không vào được API nhân viên', 403, call('GET', '/staff/refunds', customer_a))

print('Mua online qua VNPay')
with ThreadPoolExecutor(2) as pool:  # thử 5 ghế vì lỗi tranh nhau không lộ ra ở mọi lần
    races = [[status for status, _ in pool.map(lambda token: hold(token, seat), (customer_a, customer_b))] for seat in free[:5]]
check('Hai khách cùng lúc giành một ghế thì chỉ một người được', all(sorted(r) == [200, 400] for r in races), f'HTTP {races}')
buyer, other = (customer_a, customer_b) if races[0][0] == 200 else (customer_b, customer_a)

order = {'showtimeId': SHOWTIME, 'seatIds': [online], 'paymentMethod': 'VNPAY'}
booking = need('Đặt vé', call('POST', '/bookings', buyer, order))
path = f"/bookings/{booking['bookingId']}"
price, total = Decimal(str(seats()[online]['price'])), Decimal(str(booking['totalAmount']))
discount = (price * Decimal('0.02')).quantize(Decimal('1'), ROUND_HALF_UP)
check('Tổng tiền = giá ghế trừ 2% hạng SILVER', total == price - discount, f'{price} - {discount} = {total}')

pay = need('Tạo link VNPay', call('POST', path + '/vnpay/pay', buyer, {'requestId': str(uuid.uuid4())}))
sent = dict(urllib.parse.parse_qsl(urllib.parse.urlsplit(pay['payUrl']).query))
check('VNPay nhận đúng số tiền', Decimal(sent['vnp_Amount']) == total * 100, f"vnp_Amount={sent['vnp_Amount']} (tiền × 100)")

callback = {key: sent[key] for key in ('vnp_TmnCode', 'vnp_TxnRef', 'vnp_Amount')}
callback.update(vnp_BankCode='NCB', vnp_PayDate=sent['vnp_CreateDate'], vnp_TransactionNo=str(uuid.uuid4().int)[:8],
                vnp_ResponseCode='00', vnp_TransactionStatus='00')
for name, params, secret, expected in (
        ('Callback sai chữ ký bị từ chối', callback, b'chu-ky-gia', '97'),
        ('Callback sai số tiền bị từ chối', {**callback, 'vnp_Amount': '100'}, VNPAY_SECRET, '04')):
    reply = vnpay_callback(params, secret)
    status = need('Xem đơn', call('GET', path, buyer))['status']
    check(name, reply == expected and status == 'PENDING', f'RspCode {reply}, đơn {status}')

replies = [vnpay_callback(callback, VNPAY_SECRET) for _ in range(2)]  # VNPay có thể gọi lặp
paid = need('Xem đơn', call('GET', path, buyer))
tickets = [(t['seatName'], t['status']) for t in paid['tickets'] or []]
check('Callback đúng, gọi hai lần, thì có đúng một vé', paid['status'] == 'PAID' and [t[1] for t in tickets] == ['VALID'],
      f"RspCode {replies}, đơn {paid['status']}, vé {tickets}")
rejected('Ghế đã bán thì không ai giữ được nữa', 'SEAT_ALREADY_BOOKED', hold(other, online))
blocked('Khách khác không xem được đơn này', 403, call('GET', path, other))

print('Bán tại quầy rồi hủy')
need('Nhân viên giữ ghế', hold(staff, counter))
order = {'customerType': 'WALK_IN', 'showtimeId': SHOWTIME, 'seatIds': [counter], 'paymentMethod': 'CASH'}
sale = need('Tạo đơn tại quầy', call('POST', '/staff/bookings', staff, order))
path = f"/staff/bookings/{sale['bookingId']}"
cash = {'paymentRef': 'QUAY-' + uuid.uuid4().hex[:8], 'gateway': 'CASH'}
status = need('Thu tiền mặt', call('POST', path + '/confirm-payment', staff, cash))['status']
check('Thu tiền mặt', status == 'PAID', f"{sale['totalAmount']}đ, đơn {status}")

quote = need('Báo giá hủy', call('GET', path + '/cancellation-quote', staff))
rejected('Hủy với báo giá sai bị từ chối', 'QUOTE_EXPIRED_OR_CHANGED', call('POST', path + '/cancel', staff, {'quoteToken': 'sai'}))
refund = need('Hủy đơn', call('POST', path + '/cancel', staff, {'quoteToken': quote['quoteToken']}))
check('Hủy trước 24 giờ thì hoàn đủ tiền', refund['refundAmount'] == sale['totalAmount'] and refund['refundStatus'] == 'REQUESTED',
      f"trả {sale['totalAmount']}, hoàn {refund['refundAmount']}, đơn {refund['status']}, hoàn tiền {refund['refundStatus']}")
status = seats()[counter]['occupancyStatus']
check('Ghế vừa hủy bán lại được', status == 'AVAILABLE', status)

finish()
