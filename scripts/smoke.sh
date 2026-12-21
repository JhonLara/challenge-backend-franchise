#!/usr/bin/env bash
set -euo pipefail
BASE="${1:-http://localhost:8080}"
API="$BASE/api/v1"

request() {
  local args=(-fsS -H 'Content-Type: application/json' -X "$1" "$API$2")
  if [[ $# -ge 3 ]]; then args+=(-d "$3"); fi
  curl "${args[@]}"
}

id() {
  python3 -c 'import json,sys; print(json.load(sys.stdin)["id"])'
}

franchise=$(request POST /franchises '{"name":"Smoke Franchise"}' | id)
branch=$(request POST "/franchises/$franchise/branches" '{"name":"Armenia"}' | id)
first=$(request POST "/branches/$branch/products" '{"name":"Laptop","stock":10}' | id)
second=$(request POST "/branches/$branch/products" '{"name":"Monitor","stock":15}' | id)

request GET "/franchises" | python3 -c "import json,sys; data=json.load(sys.stdin); assert any(item['id']==$franchise for item in data)"
request GET "/franchises/$franchise/branches" | python3 -c "import json,sys; data=json.load(sys.stdin); assert len(data)==1 and data[0]['id']==$branch and data[0]['franchiseId']==$franchise"
request GET "/branches/$branch/products" | python3 -c "import json,sys; data=json.load(sys.stdin); assert [item['id'] for item in data]==[$first,$second] and all(item['branchId']==$branch for item in data)"

request GET "/franchises/$franchise/max-stock" | python3 -c "import json,sys; data=json.load(sys.stdin); assert len(data)==1 and data[0]['productId']==$second and data[0]['stock']==15"

request PATCH "/franchises/$franchise/name" '{"name":"New Franchise"}' >/dev/null
request PATCH "/branches/$branch/name" '{"name":"Pereira"}' >/dev/null
request PATCH "/products/$first/name" '{"name":"Renamed Laptop"}' >/dev/null
request PATCH "/products/$first/stock" '{"stock":20}' >/dev/null
request GET "/franchises/$franchise/max-stock" | python3 -c "import json,sys; data=json.load(sys.stdin); assert data[0]['productId']==$first and data[0]['stock']==20 and data[0]['branchName']=='Pereira' and data[0]['productName']=='Renamed Laptop'"

request DELETE "/branches/$branch/products/$first" >/dev/null
request DELETE "/branches/$branch/products/$second" >/dev/null
request GET "/franchises/$franchise/max-stock" | python3 -c 'import json,sys; assert json.load(sys.stdin)==[]'
request GET "/branches/$branch/products" | python3 -c 'import json,sys; assert json.load(sys.stdin)==[]'
echo "Smoke test passed: all twelve business endpoints."
