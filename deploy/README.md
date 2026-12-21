# Deploy V2 on the existing server

Pushes to branch `deploy` run `.github/workflows/deploy-server.yml`. The workflow builds the Vue frontend, pushes one backend image to Docker Hub, then deploys backend and frontend in that order. It does not change Nginx automatically.

## One-time server setup

The server already has `service-net`, `postgres-db`, `redis7`, and host Nginx. The new backend joins `service-net` and listens on host `127.0.0.1:19000`; it does not replace the old container or publish PostgreSQL/Redis ports.

For the SSH account used by Actions, create `$HOME/team-management-v2/.env.backend`. On the server, prepare the directories first (run as root, or grant the SSH user write access to `/var/www/team-management-v2/releases`):

```bash
install -d -m 755 /var/www/team-management-v2/releases
install -d -m 700 "$HOME/team-management-v2"
```

The env file must contain at least:

```dotenv
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://postgres-db:5432/NAME_OF_V2_DATABASE
DB_USERNAME=NAME_OF_V2_DB_USER
DB_PASSWORD=V2_DB_PASSWORD
REDIS_HOST=redis7
REDIS_PORT=6379
REDIS_PASSWORD=
SPRING_DATA_REDIS_SSL_ENABLED=false
CORS_ALLOWED_ORIGINS=https://bale.internal-service.site
DEVICE_FINGERPRINT_SECRET=replace-with-a-stable-random-secret
```

Use the actual V2 database name and credentials. If the local Redis has no password, leave `REDIS_PASSWORD` empty. Generate `DEVICE_FINGERPRINT_SECRET` with `openssl rand -hex 32` and keep the same value across deployments; the production profile will not start without it. Keep this file on the server only; do not commit it. The SSH account must have Docker access, `curl`, and write access to `/var/www/team-management-v2/releases`. Create that directory before the first deployment. If the Docker Hub image is private, log in to Docker Hub on the server once with a token that can pull it.

For a new, empty V2 database, set `BOOTSTRAP_ADMIN_ENABLED=true` and provide `BOOTSTRAP_ADMIN_USERNAME`, `BOOTSTRAP_ADMIN_PASSWORD` (at least 10 characters), and `BOOTSTRAP_ADMIN_FULL_NAME` for the first startup. After the admin is created, set `BOOTSTRAP_ADMIN_ENABLED=false`, remove the bootstrap password from the env file, and recreate the backend container. If `APP_PUSH_ENABLED=true`, `FIREBASE_SERVICE_ACCOUNT_JSON` is also required; leave push disabled when Firebase is not configured.

Set these Actions secrets in the repository running the workflow: `DOCKER_USERNAME`, `DOCKER_PASSWORD` (Docker Hub token), `SSH_HOST`, `SSH_USER`, `SSH_KEY` (SSH private key), and `SSH_KNOWN_HOSTS` (verified SSH host key line). `SSH_PORT` is optional and defaults to `22`. Repository secrets in another personal repository are not shared automatically.

`SSH_KNOWN_HOSTS` must contain the complete ED25519 public host-key line for the exact `SSH_HOST`: `host ssh-ed25519 AAAA...` on port 22, or `[host]:2222 ssh-ed25519 AAAA...` on port 2222. A fingerprint alone is not a known-hosts entry.

The first successful workflow run creates `/var/www/team-management-v2/current`, which points to the built frontend release. It also copies `nginx.bale.conf.example` to `$HOME/team-management-v2/deploy/` on the server. Only then update the existing Nginx site for `bale.internal-service.site` using that file as a reference, check `nginx -t`, and reload Nginx. Keep the existing enabled-site symlink and certificate files. The new `/service/` proxy passes the path through to Spring Boot; the old `/wservice/` route is no longer used. The `/avatars/` alias remains for existing avatar files.

Backend readiness checks PostgreSQL and Redis. If a new backend fails readiness, the script restores the previous V2 image when one exists, reports a failed workflow, and does not switch the frontend. Database migrations run at backend startup and are not automatically rolled back. The first V2 deployment has no previous V2 image to restore.

After a successful deployment, the script removes the uploaded frontend archive, keeps only the current and previous V2 frontend releases, and attempts to remove older tagged images from this V2 backend Docker Hub repository. It does not prune all Docker images, delete volumes, or remove the old `/var/www/teammanagementFE` site or its `spring-app` image. A failed deployment removes its staged frontend archive and unpacked release; a failed image can remain if Docker still uses it.

## Avatar storage

V2 stores uploaded profile images under `/opt/app/upload-avatar/v2/` and serves them from `/avatars/v2/`. This reuses the existing `/avatars/` Nginx alias; older avatar files stay in place. The backend container needs a persistent bind mount to that same host directory, which is configured in `compose.server.yml`. The deploy script creates the `v2` subdirectory with UID/GID `10001` after pulling the image, using the Docker daemon so the SSH account does not need direct write access to the avatar folder. The existing `/opt/app/upload-avatar/` directory must already exist.

Before deploying, confirm the existing avatar directory is readable/traversable by Nginx:

```bash
sudo namei -l /opt/app/upload-avatar
```

Generated JPEGs are normalized to 512×512 and saved with mode `0644` so the Nginx worker can read them. Each deploy also fixes read permissions on existing V2 JPEGs. When updating the live Nginx site from `nginx.bale.conf.example`, retain the existing `/avatars/` alias and add `client_max_body_size 6m;` inside `/service/`. Validate with `nginx -t` and reload Nginx. The alias and backend volume must point to the same host directory for profile images to load in production.
