#!/bin/bash
echo "Starting Leader-Follower cluster with W=1, R=5..."
docker-compose -f docker-compose-w1r5.yml up --build