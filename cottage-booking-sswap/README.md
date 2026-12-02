# Cottage Booking Service (SSWAP) - Step 2:

Extends the SSWAP service so that it can accept a Resource Instance Graph (RIG), search the cottage dataset, and return a Resource Response Graph (RRG).

## 1.2 System Architecture

The project contains:

![System Architecture](src/main/webapp/images/architecture2.png)

## 1.3 What the Servlet does

The service exposes one HTTP endpoint:
```bash
http://localhost:8080/cottage-booking-sswap/CottageBookingService
```
- **GET** returns the service Resource Description Graph (RDG) as RDF/XML.
- **POST** accepts an SSWAP RIG, reads the booking request, searches the cottage data, and returns an RRG.

For a POST request, the service:
1. Parses the incoming RDF graph.
2. Finds exactly one resource typed as booking:BookingRequest and sswap:Subject.
3. Reads and validates the nine booking input properties.
4. Searches the bundled cottages.ttl dataset and checks booked date periods.
5. Removes the empty output placeholder from the RIG and adds one sswap:Object / booking:BookingSuggestion for each match.
6. Returns the resulting RRG in the requested RDF serialization.

This step implements the SSWAP RDG/RIG/RRG exchange.

## 1.4 Requirements

- Java Development Kit (JDK) 21
- Apache Maven
- Apache Tomcat 10.1 (Jakarta Servlet 6.0)
- Apache Jena

The booking ontology at src/main/webapp/onto/booking.owl imports the Task 6 cottage ontology at:
```bash
http://localhost:8080/cottage-booking/onto/cottage.owl
```

For that ontology import to resolve at the documented URL, deploy the Task 6 application to the same Tomcat server with context path /cottage-booking. The SSWAP service itself does not load data from the Task 6 web application: a copy of the supplied cottage dataset is bundled in this project at src/main/resources/data/cottages.ttl.

## 1.5 Build and deploy

For this local setup, both the original cottage-booking WAR and the new cottage-booking-sswap WAR should be deployed to the same Tomcat server on port 8080.

### Build

From the project directory, run
```bash
mvn clean package
```

### Deploy to Tomcat

Deploy the generated target/cottage-booking-sswap.war to Apache Tomcat 11.0 using the context path.

## 1.6 HTTP endpoint

### GET — retrieve the RDG
```bash
curl -i -H 'Accept: application/rdf+xml' \
  http://localhost:8080/cottage-booking-sswap/CottageBookingService
```

Expected response: HTTP 200 with content type application/rdf+xml and the service RDG serialized as RDF/XML.

### POST - submit a RIG and receive an RRG

The POST body must be an RDF graph containing exactly one booking:BookingRequest resource. That resource must also be typed sswap:Subject and contain an sswap:mapsTo link.

Supported request Content-Type values:
- text/turtle
- application/x-turtle
- application/rdf+xml
- application/xml
The response is Turtle if the Accept header contains text/turtle. Otherwise, the service returns RDF/XML.

Submit the supplied example RIG from the project directory:
```bash
curl -i -X POST \
  http://localhost:8080/cottage-booking-sswap/CottageBookingService \
  -H 'Content-Type: text/turtle' \
  -H 'Accept: text/turtle' \
  --data-binary @cottage-booking-sswap/examples/RIG.ttl
```

To request RDF/XML instead:
```bash
curl -i -X POST \
  http://localhost:8080/cottage-booking-sswap/CottageBookingService \
  -H 'Content-Type: text/turtle' \
  -H 'Accept: application/rdf+xml' \
  --data-binary @cottage-booking-sswap/examples/RIG.ttl
```

The service returns the complete response graph, including the original request subject and its input values, with the empty output placeholder replaced by the generated suggestion objects.

## 1.7 Booking request inputs

The service reads the following properties from the booking:BookingRequest subject. All nine properties are required.

| Property | Meaning | Validation |
|---|---|---|
| `bookerName` | Name of the person requesting a cottage | Non-empty string |
| `requiredPlaces` | Minimum number of places / guests | Integer, at least 1 |
| `requiredBedrooms` | Minimum number of bedrooms | Integer, at least 1 |
| `maxDistanceFromLake` | Maximum distance from the lake, in the dataset's units (metres) | Integer, 0 or greater |
| `requiredCity` | Required nearest city | Non-empty string |
| `maxDistanceToCity` | Maximum distance to the required city, in the dataset's units (kilometres) | Integer, 0 or greater |
| `requiredDays` | Length of the requested stay | Integer from 1 to 365 |
| `startingDay` | Preferred first day of the stay | Date in strict `dd.MM.yyyy` format |
| `maxStartShift` | Maximum number of days the start may shift earlier or later | Integer from 0 to 365 |

## 1.8 Search and availability rules

The search uses the supplied Task 6 cottage RDF data, bundled at src/main/resources/data/cottages.ttl and loaded by the SSWAP application at startup.

A cottage is considered a match when:
- its capacity is at least requiredPlaces;
- its bedroom count is at least requiredBedrooms;
- its lake distance is no greater than maxDistanceFromLake;
- its nearest city matches requiredCity (case-insensitive); and
- its distance to that city is no greater than maxDistanceToCity.

For each matching cottage, the service checks candidate start dates from:
```bash
startingDay - maxStartShift  through  startingDay + maxStartShift
```

The end date is calculated as start date + requiredDays - 1. Both the requested stay and existing booked periods are treated as inclusive date intervals. A candidate is rejected if it overlaps any booked period. Suggestions are sorted by start date and then cottage address.

At the end of Step 2, the SSWAP service can publish its RDG, accept a RIG, search the bundled cottage data, and return an RRG. The Mediator is not implemented in this step; it will be added in a later step to retrieve a remote RDG, construct and submit a RIG, and present the returned RRG.