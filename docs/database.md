# Database

Flyway creates and updates the PostgreSQL tables when the backend starts. The files are in `backend/src/main/resources/db/migration`. Hibernate only checks that the tables match the code (`ddl-auto: validate`).

The H2 databases (tests and the `dev` profile) do not use Flyway. Hibernate creates their tables.

Backup and restore on a server: see [the deployment guide](deployment.md#8-backup-and-restore).

## Change the schema

Add a new file, for example `V6__add_something.sql`. Never edit a file that has already run: Flyway compares its checksum and refuses to start.

## Update a database from before Flyway

An older version let Hibernate create the tables. The backend now refuses to start on such a database, with `Found non-empty schema(s) "public" but no schema history table`. Nothing is changed in that case. Do this once:

1. Start only PostgreSQL and save the data:

   ```bash
   docker compose up -d --wait postgres
   docker compose exec -T postgres pg_dump -U medicare -Fc medicare > ~/medicare-before-flyway.dump
   ```

2. Check that the 7 tables exist: `users`, `user_profiles`, `health_records`, `lab_tests`, `risk_assessments`, `nutrition_profiles`, `diet_plans`. If one is missing, stop here: the database is older than the version this step expects.

   ```bash
   docker compose exec postgres psql -U medicare -d medicare -c '\dt'
   ```

3. Start the application once with this setting. It tells Flyway that versions 1 to 3 are already there, and runs the next ones.

   ```bash
   SPRING_FLYWAY_BASELINE_ON_MIGRATE=true scripts/start-local.sh
   ```

4. Check the result. The last line must be version 5.

   ```bash
   docker compose exec postgres psql -U medicare -d medicare -c 'select version, description, success from flyway_schema_history order by installed_rank'
   ```

The next starts do not need the setting. Do not put it in `.env`: it would hide a wrong database.
