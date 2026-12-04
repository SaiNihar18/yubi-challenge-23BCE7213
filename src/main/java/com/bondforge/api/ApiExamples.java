package com.bondforge.api;

/**
 * Example request bodies shown in Swagger UI. A test sends the ones that need no database, so they
 * cannot silently stop working.
 */
public final class ApiExamples {

    private static final String BOND_FIELDS = """
            "bondId": "DEMO-710-2034",
              "faceValue": 100,
              "couponRate": 0.071,
              "frequency": "SEMI_ANNUAL",
              "dayCount": "THIRTY_360_BOND_BASIS",
              "issueDate": "2024-04-08",
              "maturityDate": "2034-04-08",
              "businessDayConvention": "FOLLOWING",
              "calendarId": "WEEKENDS" """;

    public static final String BOND = "{\n  " + BOND_FIELDS + "\n}";

    public static final String PRICE = "{\n  \"bond\": {\n  " + BOND_FIELDS
            + "\n  },\n  \"tradeDate\": \"2026-12-04\",\n  \"yield\": 0.0712\n}";

    public static final String YIELD = "{\n  \"bond\": {\n  " + BOND_FIELDS
            + "\n  },\n  \"tradeDate\": \"2026-12-04\",\n  \"cleanPrice\": 100.45\n}";

    /** Needs the stored bond and curve from the examples above. */
    public static final String CURVE_PRICE = """
            {
              "bondId": "DEMO-710-2034",
              "tradeDate": "2026-12-04",
              "curveName": "INR-DEMO",
              "spread": 0.005
            }""";

    public static final String BATCH = """
            {
              "items": [
                {"requestId": "A", "bondId": "DEMO-710-2034", "tradeDate": "2026-12-04", "yield": 0.0712},
                {"requestId": "B", "bondId": "DEMO-710-2034", "tradeDate": "2026-12-04", "cleanPrice": 100.45}
              ]
            }""";

    public static final String CURVE = """
            {
              "name": "INR-DEMO",
              "curveDate": "2026-12-04",
              "points": [
                {"tenorYears": 0.5, "zeroRate": 0.066},
                {"tenorYears": 2, "zeroRate": 0.0688},
                {"tenorYears": 5, "zeroRate": 0.071},
                {"tenorYears": 10, "zeroRate": 0.0724}
              ]
            }""";

    public static final String DEMAND = """
            {
              "observations": [
                {"price": 99.0, "quantity": 6100},
                {"price": 99.5, "quantity": 5500},
                {"price": 100.0, "quantity": 5080},
                {"price": 100.5, "quantity": 4520},
                {"price": 101.0, "quantity": 4150}
              ],
              "issueSize": 5000
            }""";

    private ApiExamples() {
    }
}
