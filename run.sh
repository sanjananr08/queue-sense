#!/usr/bin/env sh
set -e
mvn -q clean package -DskipTests
echo "Open http://localhost:${PORT:-8080}  (admin/admin123 or staff/staff123)"
exec java -jar target/queuesense.jar
