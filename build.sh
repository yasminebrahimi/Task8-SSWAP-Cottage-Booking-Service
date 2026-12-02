
#!/bin/bash

set -e

echo "=========================================="
echo "Building and exporting WAR files"
echo "=========================================="

# Export WAR files to the local project directories
docker build \
    --target export-war \
    --output type=local,dest=. \
    .

echo ""
echo "=========================================="
echo "Building and starting Tomcat"
echo "=========================================="

docker compose up --build -d

echo ""
echo "=========================================="
echo "Build completed successfully!"
echo "=========================================="
