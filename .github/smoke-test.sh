#!/bin/sh
# Calls every endpoint of a running serve-mode application (real database) and checks the status.
# Usage: sh .github/smoke-test.sh [base-url]
set -u

base=${1:-http://localhost:8080}
api=$base/api/v1
body=$(mktemp)
failures=0

# expect STATUS METHOD URL [JSON] [HEADER]
expect() {
    want=$1
    method=$2
    url=$3
    json=${4:-}
    header=${5:-X-Smoke: 1}
    if [ -n "$json" ]; then
        got=$(curl -s -o "$body" -w '%{http_code}' -X "$method" -H 'Content-Type: application/json' \
            -H "$header" --data "$json" "$url")
    else
        got=$(curl -s -o "$body" -w '%{http_code}' -X "$method" -H "$header" "$url")
    fi
    if [ "$got" = "$want" ]; then
        echo "ok   $got $method $url"
    else
        echo "FAIL $got (wanted $want) $method $url"
        cat "$body"
        echo
        failures=$((failures + 1))
    fi
}

# contains TEXT: the last response body must include it.
contains() {
    if ! grep -q "$1" "$body"; then
        echo "FAIL response lacks $1"
        cat "$body"
        echo
        failures=$((failures + 1))
    fi
}

tries=0
until curl -sf "$base/actuator/health" >/dev/null 2>&1; do
    tries=$((tries + 1))
    if [ "$tries" -gt 60 ]; then
        echo "FAIL application did not become healthy"
        exit 1
    fi
    sleep 2
done

bond='{"bondId":"SMOKE-1","faceValue":1000000,"couponRate":0.071,"frequency":"SEMI_ANNUAL","dayCount":"THIRTY_360_BOND_BASIS","issueDate":"2024-04-08","maturityDate":"2034-04-08","businessDayConvention":"FOLLOWING","calendarId":"IN-SAMPLE"}'
changed=$(echo "$bond" | sed 's/0.071/0.072/')
curve='{"name":"SMOKE-CURVE","curveDate":"2026-12-04","points":[{"tenorYears":1,"zeroRate":0.067},{"tenorYears":10,"zeroRate":0.0724}]}'
ref='"bondId":"SMOKE-1","tradeDate":"2026-12-04"'
batch="{\"items\":[{$ref,\"yield\":0.07},{$ref,\"cleanPrice\":100.5,\"curveName\":\"SMOKE-CURVE\"},{\"bondId\":\"NOPE\",\"tradeDate\":\"2026-12-04\",\"yield\":0.07}]}"
key="Idempotency-Key: smoke-$$-$(date +%s)"

expect 201 POST "$api/bonds" "$bond"
expect 200 POST "$api/bonds" "$bond"
expect 409 POST "$api/bonds" "$changed"
expect 200 GET "$api/bonds/SMOKE-1"
contains '"faceValue":1000000'
expect 200 GET "$api/bonds?limit=5"
expect 404 GET "$api/bonds/NO-SUCH-BOND"
expect 200 GET "$api/bonds/SMOKE-1/cashflows?tradeDate=2026-12-04"
contains '"settlementDate":"2026-12-07"'
expect 201 POST "$api/curves" "$curve"
expect 200 GET "$api/curves/SMOKE-CURVE"
expect 200 GET "$api/curves/SMOKE-CURVE?date=2026-12-04"
expect 200 POST "$api/pricing/price" "{$ref,\"yield\":0.07}"
expect 200 POST "$api/pricing/yield" "{$ref,\"cleanPrice\":100.5}"
expect 200 POST "$api/pricing/curve" "{$ref,\"curveName\":\"SMOKE-CURVE\",\"spread\":0.005}"
contains '"zSpreadBps":50.0000'
expect 422 POST "$api/pricing/curve" '{"bondId":"SMOKE-1","tradeDate":"2027-06-01","curveName":"SMOKE-CURVE"}'
contains STALE_CURVE
expect 200 POST "$api/pricing/batch" "$batch" "$key"
contains '"replayed":false'
run_id=$(grep -o '"runId":[0-9]*' "$body" | head -n 1 | cut -d: -f2)
expect 200 POST "$api/pricing/batch" "$batch" "$key"
contains '"replayed":true'
expect 200 GET "$api/pricing/runs/$run_id"
contains '"errorCode":"NOT_FOUND"'
expect 200 GET "$api/bonds/SMOKE-1/pricing-history?limit=10"
contains '"curveName":"SMOKE-CURVE"'
expect 200 POST "$api/demand/elasticity" '{"observations":[{"price":99,"quantity":120},{"price":100,"quantity":100},{"price":101,"quantity":85}],"bondId":"SMOKE-1","tradeDate":"2026-12-04"}'
expect 400 POST "$api/pricing/price" '{"bondId":"SMOKE-1"}'
expect 200 GET "$base/swagger-ui/index.html"
expect 200 GET "$base/v3/api-docs"

rm -f "$body"
if [ "$failures" -gt 0 ]; then
    echo "$failures check(s) failed"
    exit 1
fi
echo "All endpoint checks passed"
