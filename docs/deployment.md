# Deployment on one Linux server

`docker-compose.prod.yml` runs the images that GitHub Actions built and tested. Nothing is built on the server.

Only Caddy is reachable from the internet, on ports 80 and 443. It handles HTTPS, sends `/api` to Spring and the rest to Next.js. The databases have no published port.

> Read [what is not ready](#what-is-not-ready) before real users register: the platform stores health data.

## 1. Server

Memory measured on a laptop, with the services at rest after one complete scenario:

| | Without the assistant | With the assistant |
|---|---|---|
| Measured | about 0.8 GB | about 2.1 GB |
| Sum of the limits in the file | 2.2 GB | 4.6 GB |
| Suggested server | 4 GB, 2 vCPU | 8 GB, 2 vCPU |
| Suggested disk | 20 GB | 40 GB |

The suggested sizes are estimates with room for the system and for updates. They were not tested under load. GitHub Actions builds the images for x86-64 (`amd64`), so an ARM server does not work.

Install Docker Engine 28 or later with the Compose plugin, and Git. Open ports 22, 80 and 443 only, in the firewall of the provider: Docker bypasses `ufw` for published ports.

## 2. Domain

Create an `A` record for the domain that points to the IPv4 address of the server. Wait until `dig +short your-domain` shows it, because Let's Encrypt checks it before giving the certificate.

Do not create an `AAAA` record. Without IPv6 in Docker, every IPv6 visitor would appear with the same address, and would share the same login limit.

## 3. Files and secrets

```bash
git clone https://github.com/eddSaad/MediCare-AI.git medicare && cd medicare
git checkout COMMIT_SHA          # a commit of main with a green CI
cp .env.prod.example .env.prod && chmod 600 .env.prod
nano .env.prod                   # the file explains each name
```

Set `IMAGE_TAG` to the same full commit SHA. Create each secret with `openssl rand -hex 32`, and keep a copy in a password manager.

The first images published on ghcr.io are private. Either make the 5 packages public on GitHub, or sign in on the server with a personal access token that only has `read:packages`:

```bash
docker login ghcr.io -u YOUR_GITHUB_NAME
```

## 4. First start

These two names are used by every command below. Set them again in each new terminal.

```bash
export COMPOSE_FILE=docker-compose.prod.yml COMPOSE_ENV_FILES=.env.prod
docker compose config --quiet    # no output = complete settings
```

Check that no other program uses ports 80 and 443:

```bash
sudo ss -ltnp '( sport = :80 or sport = :443 )'
```

Only the title line must appear. Otherwise the last column names the program, often Apache or Nginx installed with the system. If you do not need it, disable it, for example with `sudo systemctl disable --now nginx`. If another site uses it, choose another server: Caddy needs both ports to get the certificate. After the first start, these two lines show `docker-proxy`, which is normal.

```bash
docker compose pull
docker compose up -d --wait
docker compose ps
```

Open `https://your-domain` and sign in with the administrator of `.env.prod`. Change this password in the profile page: the value in `.env.prod` is only used at the first start.

If a secret is missing, Compose refuses to start. If it is a published default or is too short, Spring refuses and the reason is in `docker compose logs backend`.

Do not use `docker compose down -v`: it deletes the data.

## 5. Assistant (optional)

Add `MEDICARE_GEMINI_API_KEY` to `.env.prod`. Copy the PDF of the guide from your computer. It is never in Git and never in an image.

```bash
scp GUIDE.pdf user@server:medicare/RAG/doc/
```

Then, on the server, start the services and load the guide once:

```bash
chmod 644 RAG/doc/*.pdf
docker compose --profile rag pull
docker compose --profile rag up -d --wait
docker compose --profile rag exec rag python -m scripts.ingest
```

Add `--profile rag` to the later commands too. The questions of the users are sent to Google.

## 6. Update

```bash
scripts/backup-db.sh
git fetch && git checkout NEW_COMMIT_SHA
nano .env.prod                   # IMAGE_TAG=NEW_COMMIT_SHA
docker compose pull
docker compose up -d --wait
```

Flyway updates the tables when the backend starts. The site is unavailable while the backend restarts.

## 7. Return to the previous version

Do the same steps with the previous SHA. This works when the newer version only added to the tables, as all the migrations do today. If a later migration removes or changes something, also restore the backup made before the update: changes made since then are lost.

## 8. Backup and restore

```bash
scripts/backup-db.sh                       # saves in backups/, keeps the 14 most recent
scripts/restore-db.sh backups/FILE.dump    # puts one back
```

The restore loads the file in a new database, then switches. The current database is renamed, not deleted.

For one backup each night, run `crontab -e` and add:

```
15 3 * * * cd /home/USER/medicare && scripts/backup-db.sh >> backups/backup.log 2>&1
```

A backup on the same server does not protect against its loss. Copy the files elsewhere, encrypted: they contain health data. The guide is not in the backup, because it can be loaded again from the PDF.

## 9. Logs

```bash
docker compose logs --tail 100 backend
docker compose logs -f
```

Each service keeps at most 3 files of 10 MB. Docker restarts a service that stops, and all of them after a reboot. Nobody is warned when this happens.

## What is not ready

- **Forgotten password:** there is no mail server, so nobody can reset a lost password, not even an administrator. Addresses are not verified at registration.
- **Diet plans:** the meals come from the demo provider, and the page says so.
- **Medical and legal review:** the platform stores health data and sends questions to Google. A legal basis, a privacy notice, consent and a medical review are needed first. This guide does not cover them.
- **Monitoring and off-site backups:** to be set up by hand.
- **One server:** a failure stops the site. The login limit is kept in memory and restarts with the backend.
