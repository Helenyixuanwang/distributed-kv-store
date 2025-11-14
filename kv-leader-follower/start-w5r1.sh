#!/bin/bash
echo "Starting Leader-Follower cluster with W=5, R=1..."
docker-compose -f docker-compose-w5r1.yml up --build