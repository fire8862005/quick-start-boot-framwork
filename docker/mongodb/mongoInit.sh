#!/usr/bin/env bash
set -e

echo "Creating mongo users..."
mongosh --host localhost --port 27017 -u root -p 123456 --authenticationDatabase admin <<'EOF'
db = db.getSiblingDB('admin');
if (!db.getUser('admin')) {
  db.createUser({
    user: 'admin',
    pwd: '123456',
    roles: [{ role: 'userAdminAnyDatabase', db: 'admin' }]
  });
}

db = db.getSiblingDB('hi');
if (!db.getUser('test')) {
  db.createUser({
    user: 'test',
    pwd: '123456',
    roles: [{ role: 'readWrite', db: 'hi' }]
  });
}
EOF
echo "Mongo users created."
