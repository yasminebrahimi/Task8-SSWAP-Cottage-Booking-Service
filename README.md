# Cottage Booking & SSWAP Service

A Java / Maven application suite containing four web applications that are built as WAR files and deployed together in one Apache Tomcat 11 container:

1. Cottage Booking – the original cottage-search application.
2. Cottage Booking SSWAP – exposes the cottage-search functionality as an SSWAP semantic web service.
3. Cottage Booking Mediator – provides the mediator application for submitting requests to a remote service and viewing its response. **Task 8:** extended with a run-time ontology alignment module.
4. Fake Cottage Service (Task 8) – imitates the SSWAP services of Group 05 and Group 06 (their RDGs, RRGs and ontologies) so the Mediator can be tested against different ontologies.

The Docker setup uses a multi-stage Dockerfile. Each Maven project is built independently, the three WAR files are exported to their respective local target/ directories, and the same WAR files are deployed to Tomcat.

## 1. Project Structure

```text
.
├── README.md
├── Dockerfile
├── docker-compose.yml
├── build.sh
│
├── cottage-booking/
│   ├── pom.xml
│   ├── src/
│   └── target/                  # Generated cottage-booking.war
│
├── cottage-booking-sswap/
│   ├── pom.xml
│   ├── src/
│   └── target/                  # Generated cottage-booking-sswap.war
│
└── cottage-booking-mediator/
    ├── pom.xml
    ├── src/
    └── target/                  # Generated cottage-booking-mediator.war
```
The target/ directories are Maven build output directories. They do not need to be committed to Git; Maven/Docker generates the WAR files there.

## 2. Technologies

| Technology | Version |
|---|---|
| Java | 25 |
| Apache Maven | 3.9 |
| Apache Tomcat | 11 |
| Jakarta Servlet | 6.0 |
| Docker | Latest |
| Docker Compose | Latest |
| Apache Jena | As specified in `pom.xml` |

## 3. Docker Architecture

Both applications are built independently using Maven and deployed into the same Tomcat container.

```text
                    Docker Compose
                          |
                          |
                  Cottage Booking
                      Container
                          |
                  Apache Tomcat 11
                      Port 8080
                          |
    +----------+------------+-----------------------------+
    |                       |                             |
    |                       |                             |
Cottage Booking        SSWAP Service                    Mediator
    |                       |                             |
cottage-booking.war   cottage-booking-sswap.war  cottage-booking-mediator.war  
    |                       |                             |
    +-----------------------+-----------------------------+
                            |
                    Host Port 8080
```

## 4. Prerequisites

Install the following software:

- Docker Desktop
- Docker Compose

Verify the installations:

```bash
docker --version
docker compose version
```

Java and Maven do not need to be installed locally because the Dockerfile uses Maven and JDK 25 to build both applications.

## 5. Build and Run the Applications

Open a terminal in the project root directory (`CottageBookingService`).

### Build Docker image and start Tomcat

```bash
./build.sh
```

This command:

1. Builds the Cottage Booking Maven application.
2. Builds the SSWAP Cottage Booking Maven application.
3. Creates a combined Docker image.
4. Deploys both WAR files into Tomcat 11.
5. Starts the Tomcat container.
6. Maps container port `8080` to host port `8080`.

### Check running containers

```bash
docker ps
```

### View Tomcat logs

```bash
docker logs -f cottage-booking
```

Wait until Tomcat reports that the applications have been deployed successfully.

## 7. Access the Applications

Both applications are accessible through the same port, using different context paths.

| Application | URL |
|---|---|
| Cottage Booking | http://localhost:8080/cottage-booking/ |
| Cottage Booking SSWAP | http://localhost:8080/cottage-booking-sswap/ |
| Cottage Booking Mediator | http://localhost:8080/cottage-booking-mediator/ |
| Fake services (Task 8) | http://localhost:8080/fake-cottage-service/ |

**Note:** Individual servlet endpoints may require additional paths after these application context paths.


## 8. Task 8 – Run-time ontology alignment

### How it works
1. The Mediator GETs the remote RDG. If no confirmed alignment exists for that service URL,
   the **alignment module** collects the remote request terms (from the RDG subject, or from the
   remote ontology via `rdfs:domain` – ontologies are found through `owl:imports`, class namespaces
   and the optional *Remote ontology URL(s)* field) and compares them with our `booking.owl` terms.
2. A popup shows the proposed correspondences with their confidence. Pairs below the threshold
   (default 0.70) must be chosen manually; any pair can be changed. On confirmation the alignment
   is saved.
3. The RIG is created with the remote property names and datatypes (e.g. `svc:people "4"^^xsd:positiveInteger`)
   and POSTed. When the RRG arrives the same is done for the response: the module also finds the
   path to each suggestion (e.g. `svc:hasSuggestion`) and 2-step property paths
   (e.g. `svc:suggestedCottage / cb:address`).
4. The RRG is read through the confirmed alignment and converted to our format
   (e.g. `2027-06-18` → `18.06.2027`), so the existing frontend shows the results unchanged.

### Similarity measure (own implementation, `alignment/Similarity.java`)
`total = 0.25 · name + 0.55 · token + 0.20 · datatype` (× 0.97 for 2-step paths)
* **name** – Jaro-Winkler of the local names (a name contained in the other scores at least 0.5 + 0.5·shorter/longer)
* **token** – camelCase words, light stemming, weighted symmetric Monge-Elkan; equal word = 1,
  synonym = 0.9 (e.g. places ≈ people, day ≈ date), similar spelling = 0.85·JW; generic words
  (required, actual, max, suggested, …) have weight 0.25
* **datatype** – compatibility of integer / text / date / URI / resource
* response terms known only from the ontology (no values in the RRG) × 0.85, so data-carrying terms win
* Greedy one-to-one assignment (best pairs first).

### Fake remote services
| Team | Service URL |
|---|---|
| Group 05 | http://localhost:8080/fake-cottage-service/group05/CottageBookingService |
| Group 06 | http://localhost:8080/fake-cottage-service/group06/CottageBookingService |

GET returns the team's RDG, POST returns the team's example RRG; `?lastRig` shows the last RIG received.
Group 05's `cottage-service.ttl` contains three Turtle syntax errors (class definitions ending with `;`),
so the fake service serves a copy where only those three characters are fixed (original kept as
`cottage-service.original.ttl`).

### Alignment files
Every alignment is saved to its own files in `./alignments` (mounted into the container):
* `<service>.json` – used by the Mediator,
* `<service>.rdf` – the same cells in the Alignment API RDF format.

Use **Reset alignment** in the Mediator to forget an alignment and build it again.

### Demo
1. Open http://localhost:8080/cottage-booking-mediator/
2. Click **Group 05 (fake service)** or **Group 06 (fake service)** → **Search cottages** → confirm the request alignment → confirm the response alignment.
3. Click **Our Cottage booking service** → **Search cottages** (identity alignment).

## 9. Important Notes

- Both applications run independently as separate WAR deployments.
- Only one Tomcat 11 instance is running.
- Both applications share port `8080`.
- Tomcat automatically assigns context paths based on WAR filenames.
- Each application is built using its own Maven project and dependencies.
- Rebuilding the Docker image is necessary after changing application source code.

## 10. License

This project was developed for educational and academic purposes as part of the Semantic Technologies coursework.