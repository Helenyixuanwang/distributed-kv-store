#!/bin/bash
echo "Stopping all Leader-Follower clusters..."
docker-compose -f docker-compose-w5r1.yml down
docker-compose -f docker-compose-w1r5.yml down
docker-compose -f docker-compose-w3r3.yml down
echo "All clusters stopped."
