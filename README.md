# GymGuide

Equipment-aware weekly workout planner (Java 21 · Spring Boot · JWT · H2/Postgres).

Pick your gym’s machines, set training days and session length, get a personalized plan, then walk through each exercise with form cues and common mistakes. Every exercise is editable per user (name, steps, do's/don'ts, notes, own photos, sets/reps/rest) — private and encrypted. Accounts are isolated; recovery uses a security question + one-time code (no email keys required).

## Demo

![GymGuide walkthrough](docs/gymguide-demo.gif)

<video src="docs/gymguide-demo.mp4" controls muted playsinline poster="docs/gymguide-demo.jpg" width="100%"></video>

[Watch the walkthrough](docs/gymguide-demo.mp4)

## Run locally

```bash
./mvnw spring-boot:run
```

Open http://localhost:8080. `./data/` is created automatically and is git-ignored.

```bash
./mvnw test
```

## Run on EC2

Open inbound TCP **8080** in your EC2 Security Group, or **80/443** if using Nginx.

### Option A — Docker Compose

```bash
git clone https://github.com/NifulIslam/GymGuide.git && cd GymGuide
cp .env.example .env && chmod 600 .env
openssl rand -base64 32
openssl rand -base64 32

docker compose up -d --build
```

Put the two generated values in `.env` as `APP_JWT_SECRET` and `APP_ENCRYPTION_KEY`.

Open `http://<EC2-PUBLIC-IP>:8080`. Data persists in the `gymguide_data` volume (H2). To use PostgreSQL instead, set `DATABASE_URL=jdbc:postgresql://postgres:5432/gymguide` plus credentials in `.env` and run `docker compose --profile postgres up -d --build`.

### Option B — Java 21 + systemd

Install Java 21 with `sudo apt install -y openjdk-21-jdk-headless` on Ubuntu, or `sudo dnf install -y java-21-amazon-corretto-headless` on Amazon Linux 2023.

```bash
sudo mkdir -p /opt/gymguide && sudo chown "$USER:$USER" /opt/gymguide
git clone https://github.com/NifulIslam/GymGuide.git /opt/gymguide
cd /opt/gymguide
./mvnw -DskipTests package
cp .env.example .env && chmod 600 .env
```

Set `APP_JWT_SECRET` and `APP_ENCRYPTION_KEY` in `.env` with `openssl rand -base64 32`. Edit `User=` in `deploy/gymguide.service` if the account is not `ubuntu`.

```bash
sudo cp deploy/gymguide.service /etc/systemd/system/gymguide.service
sudo systemctl daemon-reload && sudo systemctl enable --now gymguide
curl -s http://127.0.0.1:8080/actuator/health
```

### Update later

```bash
git pull
docker compose up -d --build
./mvnw -DskipTests package && sudo systemctl restart gymguide
```

Use the Docker line or the systemd lines, matching how the app was installed.

### Public HTTPS link with ngrok

Works on your own PC or a server. A free ngrok account gets one permanent dev domain (`https://<name>.ngrok-free.dev`), so the link survives restarts.

```bash
curl -sSL https://ngrok-agent.s3.amazonaws.com/ngrok.asc | sudo tee /etc/apt/trusted.gpg.d/ngrok.asc >/dev/null
echo "deb https://ngrok-agent.s3.amazonaws.com bookworm main" | sudo tee /etc/apt/sources.list.d/ngrok.list
sudo apt update && sudo apt install -y ngrok

ngrok config add-authtoken <TOKEN>
ngrok http 8080
```

The token comes from dashboard.ngrok.com. On Amazon Linux, download the tgz from ngrok.com/download instead of the apt steps.

Run it permanently:

```bash
sudo mkdir -p /etc/ngrok
sudo cp deploy/ngrok.yml.example /etc/ngrok/ngrok.yml
sudo nano /etc/ngrok/ngrok.yml && sudo chmod 600 /etc/ngrok/ngrok.yml
sudo ngrok service install --config /etc/ngrok/ngrok.yml
sudo ngrok service start
```

Paste the authtoken into `/etc/ngrok/ngrok.yml`. In `.env` set `FORWARD_HEADERS=native` so rate limits see real visitor IPs, and keep 8080 private with `SERVER_ADDRESS=127.0.0.1` for systemd or `PUBLISH_ADDRESS=127.0.0.1` for Docker. Restart the app. The free plan allows about 20k requests and 1 GB per month, and visitors see a one-time browser warning page.

### Optional: Nginx / HTTPS

Copy `deploy/nginx.conf` to Nginx, set `FORWARD_HEADERS=native` and `SERVER_ADDRESS=127.0.0.1` in `.env`, restart the app, and run Certbot for TLS.

---

Exercise photos: [free-exercise-db](https://github.com/yuhonas/free-exercise-db) (Unlicense).

## License

**Proprietary — All Rights Reserved.** See [LICENSE](LICENSE).
