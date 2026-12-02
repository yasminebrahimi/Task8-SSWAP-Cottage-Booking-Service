# Cottage Booking Mediator — Step 4

Step 4 adds the browser frontend to the Step 3 Mediator application. The same application now provides a web page for entering booking requirements and displaying the suggestions returned by the remote SSWAP Cottage Booking service.

## 1. How the application works

Open the Mediator page in a browser. The page collects the remote SSWAP endpoint URL and the nine booking inputs. When the user submits the form:

1. The browser sends the form values to the Mediator's `/api/search` endpoint.
2. The Mediator retrieves the remote service's Resource Description Graph (RDG).
3. It fills the input mapping and creates a Resource Instance Graph (RIG).
4. It POSTs the RIG to the remote SSWAP service.
5. It parses the returned Resource Response Graph (RRG).
6. It returns the suggestions as JSON.
7. The browser displays the booking suggestions as result cards, including cottage images when available, address, booking number, booking period, capacity, bedrooms, distance from the lake, and nearest city information.

The Mediator does not search the cottage dataset itself. The remote SSWAP service performs the cottage matching.

## 2. Requirements

- JDK 21
- Apache Maven
- Apache Tomcat 10.1 (Jakarta Servlet 6.0)
- Step 2 `cottage-booking-sswap` deployed and running on the same Tomcat instance (or accessible from the Mediator server)
- Original Task 6 `cottage-booking` application deployed at `/cottage-booking` (recommended so the imported domain ontology URI and cottage image URLs resolve)

## 3. Build and deploy

### Build

Fromt the project directory, run:
```bash
mvn clean package
```

### Deploy to Tomcat

Deploy the WAR to Tomcat 10.1 with the context path:

```text
/cottage-booking-mediator
```

Keep the SSWAP service deployed at:

```text
/cottage-booking-sswap
```

The sample remote endpoint is:

```text
http://localhost:8080/cottage-booking-sswap/CottageBookingService
```

All three applications can run on the same Tomcat instance. Keep the original Task 6 app at `/cottage-booking` so the ontology import and returned cottage image URLs can resolve. If your Tomcat host or port differs, change the remote endpoint URL in the Mediator form.

## 4. Open and use the frontend

Start Tomcat and open:

```text
http://localhost:8080/cottage-booking-mediator/
```

The form contains the nine Task 6 booking inputs:

| Input | Meaning | Sample value |
|---|---|---|
| Booker name | Name of the person requesting the booking | Yasmin Ebrahimi |
| Required places | Minimum number of people the cottage must accommodate | 4 |
| Required bedrooms | Minimum number of bedrooms | 2 |
| Maximum distance from lake | Maximum distance in metres | 50 |
| Nearest city | Required nearest city | Savonlinna |
| Maximum distance to city | Maximum distance in kilometres | 10 |
| Required days | Length of the stay | 3 |
| Preferred starting day | Preferred first day, in `dd.MM.yyyy` format | 15.12.2026 |
| Maximum start-date shift | Number of days the start may move earlier or later | 1 |

The form is pre-filled with the example values from the supplied Step 2 RIG. You can edit them before searching. The remote SSWAP service URL field must contain the full endpoint URL, not only the application root or ontology URL.

Click **Search cottages**. A status message indicates that the Mediator is contacting the remote service. On success, the page displays the number of suggestions and a card for each suggestion. If no cottage matches, the page displays a no-results message. Use **Reset values** to restore the sample values and clear the current results.

## 6. Expected sample result

With the sample values and the supplied cottage dataset, the service should return three suggestions for Cottage1:

| Booking number | Start date | End date |
|---|---|---|
| BK-1001 | 14.12.2026 | 16.12.2026 |
| BK-1002 | 15.12.2026 | 17.12.2026 |
| BK-1003 | 16.12.2026 | 18.12.2026 |

Booking numbers may differ if the SSWAP service has processed other searches since its most recent restart.

## 7. API and frontend files

The frontend submits `application/x-www-form-urlencoded` data to:

```text
POST /cottage-booking-mediator/api/search
```

The backend returns JSON. The frontend uses the following response fields for each suggestion:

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
- `suggestedCottage`

Frontend files:

```text
src/main/webapp/
├── index.html          # Booking form and results area
├── css/styles.css      # Responsive page styling
├── js/app.js           # Form submission and result rendering
└── WEB-INF/web.xml     # Welcome page and Mediator API mapping
```

The page and API are served from the same web application, so no browser CORS configuration is needed.

## 8. Troubleshooting

- **404 when opening the page:** Check that the WAR is deployed with context path `/cottage-booking-mediator` and that `index.html` is inside `src/main/webapp`.
- **404 from `/api/search`:** Check that the updated `web.xml` and `MediatorServlet` are included in the deployed WAR.
- **Could not reach remote SSWAP service:** Confirm that the Step 2 app is running and that the endpoint URL in the form is correct. The URL is contacted by the Mediator server, so `localhost` refers to the machine running Tomcat.
- **HTTP 400:** Check the required fields and use `dd.MM.yyyy` for the preferred starting day.
- **HTTP 502 or 504:** The remote service returned an error, an invalid RDF graph, or did not respond before the timeout. Check the SSWAP application and Tomcat logs.
- **Suggestions appear but images do not:** Confirm that the image URLs returned by the SSWAP service are reachable from the browser. The result details remain visible if an image cannot load.

## 9. Project structure

```text
cottage-booking-mediator/
├── src/main/java/fi/jyu/ties4520/cottage/mediator/
│   ├── MediatorServlet.java
│   ├── SswapMediator.java
│   ├── BookingSearchInput.java
│   ├── BookingSuggestion.java
│   └── MediatorException.java
├── src/main/webapp/
│   ├── index.html
│   ├── css/styles.css
│   ├── js/app.js
│   └── WEB-INF/web.xml
├── examples/POST-mediator-test.sh
├── README.md
├── README-STEP3.md
└── pom.xml
```

## 10. Step 4 scope

At the end of Step 4, the Mediator application has both the backend SSWAP communication logic from Step 3 and a browser frontend that calls it. The next step is integration testing of the complete Task 7 workflow and packaging/deployment checks.
