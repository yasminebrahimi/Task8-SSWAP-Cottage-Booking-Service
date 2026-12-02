# Cottage Booking Mediator — Step 3

It implements the **Mediator backend** for the Cottage Booking SSWAP service. It is a separate Java / Jakarta Servlet web application. The browser interface will be added in Step 4.

## 1. What the Mediator does

The Mediator exposes this endpoint:

```bash
http://localhost:8080/cottage-booking-mediator/api/search
```

The browser sends the remote SSWAP service URL and the nine booking inputs to the Mediator. The Mediator then performs the SSWAP exchange:

1. Sends HTTP `GET` to the supplied SSWAP service URL to retrieve its Resource Description Graph (RDG).
2. Parses the RDG as RDF using Apache Jena.
3. Finds the `sswap:Subject` mapping and fills its nine booking input properties.
4. Serializes the updated graph as RDF/XML. This is the Resource Instance Graph (RIG).
5. Sends HTTP `POST` to the same SSWAP service URL with the RIG.
6. Receives and parses the Resource Response Graph (RRG).
7. Extracts each `sswap:Object` booking suggestion and returns the results to the browser as JSON.

The Mediator does not search the cottage dataset itself. The remote SSWAP service remains responsible for searching and generating the RRG.

## 2. Requirements

- Java Development Kit (JDK) 21
- Apache Maven
- Apache Tomcat 10.1 (Jakarta Servlet 6.0)
- The Step 2 `cottage-booking-sswap` application deployed and running

The Mediator uses Java's built-in `java.net.http.HttpClient` for HTTP and Apache Jena ARQ 6.3.0 for RDF parsing and serialization.

## 3. Build and deploy
For this setup, `cottage-booking-sswap` application shoule be deployed and running.

### Build

From the project directory, run:

```bash
mvn clean package
```

### Deploy to Tomcat

Deploy the WAR to the same Tomcat 11.0 instance as the SSWAP service. Keep the context path:

```text
/cottage-booking-mediator
```

The Step 2 SSWAP application should be deployed at:

```text
/cottage-booking-sswap
```

Its endpoint URL is:

```text
http://localhost:8080/cottage-booking-sswap/CottageBookingService
```

The Mediator sends both the RDG `GET` and RIG `POST` to the exact endpoint URL entered by the client.

## 4. Mediator API

### Request

The endpoint accepts HTTP `POST` with content type `application/x-www-form-urlencoded`.

| Parameter | Meaning | Validation |
|---|---|---|
| `serviceUrl` | Full URL of the remote SSWAP endpoint | Absolute HTTP or HTTPS URL |
| `bookerName` | Name of the booker | Required text |
| `requiredPlaces` | Minimum number of places | Integer, at least 1 |
| `requiredBedrooms` | Minimum number of bedrooms | Integer, at least 1 |
| `maxDistanceFromLake` | Maximum distance from lake, metres | Integer, 0 or greater |
| `requiredCity` | Required nearest city | Required text |
| `maxDistanceToCity` | Maximum distance to city, kilometres | Integer, 0 or greater |
| `requiredDays` | Requested stay duration | Integer from 1 to 365 |
| `startingDay` | Preferred first day | Valid date in `dd.MM.yyyy` format |
| `maxStartShift` | Maximum earlier/later start-date shift | Integer from 0 to 365 |

### Successful response

The API returns JSON with `success`, `serviceUrl`, `count`, and a `suggestions` array. Each suggestion contains:

- `bookerName`
- `bookingNumber`
- `cottageAddress`
- `cottageImage`
- `actualCapacity`
- `actualBedrooms`
- `actualDistanceFromLake`
- `nearestCityName`
- `actualDistanceToCity`
- `bookingStart`
- `bookingEnd`
- `suggestedCottage` (the cottage URI)

If the SSWAP service finds no matches, the Mediator returns HTTP `200` with `count: 0` and an empty `suggestions` array.

## 5. Test the Mediator

First start Tomcat and check that both applications are deployed. Then run the test script from the `cottage-booking-mediator` project directory:

```bash
bash examples/POST-mediator-test.sh
```

The script submits the sample request values used in the Step 2 RIG example. You can override the two endpoint URLs if your Tomcat host or port is different:

```bash
MEDIATOR_URL='http://localhost:8080/cottage-booking-mediator/api/search' \
SSWAP_SERVICE_URL='http://localhost:8080/cottage-booking-sswap/CottageBookingService' \
bash examples/POST-mediator-test.sh
```

On Windows PowerShell, use `curl.exe` from the project directory:

```powershell
curl.exe -i -X POST `
  http://localhost:8080/cottage-booking-mediator/api/search `
  -H "Content-Type: application/x-www-form-urlencoded" `
  --data-urlencode "serviceUrl=http://localhost:8080/cottage-booking-sswap/CottageBookingService" `
  --data-urlencode "bookerName=Yasmin Ebrahimi" `
  --data-urlencode "requiredPlaces=4" `
  --data-urlencode "requiredBedrooms=2" `
  --data-urlencode "maxDistanceFromLake=50" `
  --data-urlencode "requiredCity=Savonlinna" `
  --data-urlencode "maxDistanceToCity=10" `
  --data-urlencode "requiredDays=3" `
  --data-urlencode "startingDay=15.12.2026" `
  --data-urlencode "maxStartShift=1"
```

### Expected sample result

For the supplied cottage dataset and sample values, the Mediator should return three suggestions for Cottage1:

| Booking number | Start date | End date |
|---|---|---|
| BK-1001 | 14.12.2026 | 16.12.2026 |
| BK-1002 | 15.12.2026 | 17.12.2026 |
| BK-1003 | 16.12.2026 | 18.12.2026 |

The exact booking numbers can change if the SSWAP service has already processed requests since its most recent restart.

## 6. Error responses

The API returns a JSON error object, for example:

```json
{"success":false,"error":"Could not reach the remote SSWAP service..."}
```

| HTTP status | Meaning |
|---|---|
| `400 Bad Request` | Missing/invalid input or invalid service URL |
| `502 Bad Gateway` | Remote service could not be reached, returned a non-success status, or returned invalid RDF |
| `504 Gateway Timeout` | Remote service did not respond within the request timeout |
| `500 Internal Server Error` | Unexpected Mediator-side error; details are written to the Tomcat log |

The Mediator accepts HTTP and HTTPS service URLs. Use a trusted SSWAP endpoint; the URL is contacted by the server, not by the browser.

## 7. Project structure

```text
cottage-booking-mediator/
├── src/main/java/fi/jyu/ties4520/cottage/mediator/
│   ├── MediatorServlet.java       # HTTP API used by the browser
│   ├── SswapMediator.java         # GET RDG -> create RIG -> POST -> parse RRG
│   ├── BookingSearchInput.java    # Validated booking inputs
│   ├── BookingSuggestion.java     # One parsed RRG result
│   └── MediatorException.java     # Upstream error and HTTP status
├── src/main/webapp/WEB-INF/web.xml
├── examples/
│   └── POST-mediator-test.sh
└── pom.xml
```

## 8. Scope of Step 3

At the end of Step 3, the Mediator backend can communicate with the remote SSWAP service and return parsed suggestions as JSON. It does not yet include the user interface. Step 4 adds the browser frontend and connects it to `/api/search`.
