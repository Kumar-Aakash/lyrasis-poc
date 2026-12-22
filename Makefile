# SPDX-License-Identifier: ECL-2.0
# Lyrasis CST Interoperability Phase II - local POC. Unofficial, fictional data, local Docker only.
# Run `make help` for the list. Every target talks to localhost only.

SHELL := /bin/bash
.DEFAULT_GOAL := help

# Local secrets (written by `make env`, gitignored). Exported so the scripts and
# `docker compose` read them from the environment, never from the command line.
-include .env
export

COMPOSE := docker compose
DSPACE  := http://localhost:8080/server/api
ASPACE  := http://localhost:8081/

.PHONY: help env up wait ui down stop logs ps reset seed seed-dspace seed-grant seed-aspace \
        samples build-c test test-a test-b test-c verify verify-a verify-b verify-c contrast \
        restart-aspace demo check-env

help: ## List the targets
	@grep -hE '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  make %-15s %s\n", $$1, $$2}'

env: ## Write .env with random local passwords (never overwrites)
	@bash scripts/init-env.sh

check-env:
	@test -f .env || { echo "No .env yet: run make env"; exit 1; }

up: check-env ## Start DSpace 9.5 and ArchivesSpace 4.2.1 and wait until both answer
	$(COMPOSE) up -d
	@$(MAKE) --no-print-directory wait

wait: ## Wait for DSpace and ArchivesSpace to answer (the first start takes several minutes)
	@printf 'Waiting for DSpace REST'; for i in $$(seq 1 120); do \
	  curl -sf -o /dev/null $(DSPACE) && break; printf '.'; sleep 5; done; \
	  curl -sf -o /dev/null $(DSPACE) && echo ' up' || { echo ' not up yet: make logs'; exit 1; }
	@printf 'Waiting for ArchivesSpace staff UI'; for i in $$(seq 1 120); do \
	  [ "$$(curl -s -o /dev/null -w '%{http_code}' $(ASPACE))" = 200 ] && break; printf '.'; sleep 5; done; \
	  [ "$$(curl -s -o /dev/null -w '%{http_code}' $(ASPACE))" = 200 ] && echo ' up' || { echo ' not up yet: make logs'; exit 1; }

ui: check-env ## Also start the DSpace Angular UI (port 4000) and the POC console (port 4300)
	$(COMPOSE) --profile ui up -d --build

stop: ## Stop the containers and keep the data
	$(COMPOSE) --profile ui stop

down: ## Remove the containers and keep the data volumes
	$(COMPOSE) --profile ui down

reset: ## Remove the containers AND all demo data (asks first)
	@read -p "Delete every POC container and data volume? Type yes: " a; [ "$$a" = yes ] || { echo "Nothing deleted"; exit 1; }
	$(COMPOSE) --profile ui down --volumes

logs: ## Follow the logs (Ctrl+C to stop)
	$(COMPOSE) --profile ui logs -f --tail=100

ps: ## Show the containers
	$(COMPOSE) --profile ui ps

seed: seed-dspace seed-grant seed-aspace ## Load the fictional Rao papers into DSpace and ArchivesSpace (safe to repeat)

# seed-dspace.sh reads ADMIN_PASSWORD and SERVICE_PASSWORD. `-e NAME` with no value passes
# them from this environment without putting a password on a command line.
seed-dspace: export ADMIN_PASSWORD = $(DSPACE_ADMIN_PASSWORD)
seed-dspace: export SERVICE_PASSWORD = $(DSPACE_SERVICE_PASSWORD)
seed-dspace: check-env
	$(COMPOSE) exec -T -e ADMIN_EMAIL="$(DSPACE_ADMIN_EMAIL)" -e ADMIN_PASSWORD \
	  -e SERVICE_EMAIL="$(DSPACE_SERVICE_USER)" -e SERVICE_PASSWORD dspace bash /seed/seed-dspace.sh

seed-grant: check-env
	python3 scripts/dspace_grant_service.py

seed-aspace: check-env
	ruby scripts/seed_aspace.rb

samples: ## Write the fictional sample PDF and METS ZIP into sample-data/
	python3 scripts/make_sample_files.py

build-c: ## Build the Package C Java client, with JavaClient2.0 for the comparison
	cd c-vivo-spike && mvn -q -Pjavaclient2 package -DskipTests

test: test-a test-b test-c ## Run every offline test (no Docker needed)

test-a: ## Package A RSpec (fakes, no network)
	cd plugins/dspace_linking/frontend && rspec spec

test-b: ## Package B RSpec (fakes, no network)
	cd plugins/sword_deposit/frontend && rspec spec

test-c: ## Package C JUnit (local stub server)
	cd c-vivo-spike && mvn -q test

verify: verify-a verify-b verify-c ## Run every live acceptance check against the local stack

verify-a: check-env ## Package A live checks (needs make up seed)
	python3 scripts/verify_package_a.py

verify-b: check-env ## Package B live checks (needs make up seed)
	python3 scripts/verify_package_b.py

verify-c: check-env build-c ## Package C live checks (needs make up seed)
	python3 scripts/verify_package_c.py

contrast: ## WCAG 2.2 contrast check for the theme and console colours
	python3 scripts/contrast_check.py

restart-aspace: ## Restart ArchivesSpace after editing a plugin (about a minute)
	$(COMPOSE) restart archivesspace
	@$(MAKE) --no-print-directory wait

demo: up seed ui ## Everything for the walkthrough in docs/demo-script.md
	@echo "Staff UI http://localhost:8081  Public UI http://localhost:8082  DSpace UI http://localhost:4000  Console http://localhost:4300"
