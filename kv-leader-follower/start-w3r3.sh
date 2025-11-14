#!/bin/bash
echo "Starting Leader-Follower cluster with W=3, R=3..."
docker-compose -f docker-compose-w3r3.yml up --build