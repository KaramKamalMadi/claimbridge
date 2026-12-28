# PolicyCore simulation

WireMock mappings that stand in for the legacy PolicyCore SOAP service. The same files are used by the
route tests (WireMock container started by `PolicyCoreMockConfiguration`) and by Docker Compose
(`policycore-mock`, http://localhost:8089/policycore).

| Policy number | Answer |
|---------------|--------|
| `POL-00000000` | SOAP fault `PolicyNotFound` |
| `POL-99999999` | Policy cancelled, coverage 2015-01-01 to 2020-12-31 |
| `POL-00000503` | HTTP 503 with an HTML page (server down) |
| `POL-00000500` | SOAP fault without detail (internal error) |
| any other | Active household policy (`Hausrat`) since 2020-01-01, open-ended |
