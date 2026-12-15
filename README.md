# GymGuide

Equipment-aware weekly workout planner (Java 21 · Spring Boot · JWT · H2/Postgres).

Pick your gym’s machines, set training days and session length, get a personalized plan, then walk through each exercise with form cues and common mistakes. Accounts are isolated; recovery uses a security question + one-time code (no email keys required).

## Run locally

```bash
# Java 21
./mvnw spring-boot:run
```

Open http://localhost:8080 · `./data/` is created automatically (git-ignored).

```bash
./mvnw test
./mvnw -DskipTests package && java -jar target/gymguide-1.0.0.jar
```

## Deploy (JVM host)

Set `APP_JWT_SECRET`, `APP_ENCRYPTION_KEY`, `APP_REQUIRE_KEYS=true`. Optional: Postgres via `DATABASE_URL`. See `.env.example`.

> GitHub Pages hosts the **project site only** (static). The Spring Boot API must run on a JVM host or locally.

Exercise photos: [free-exercise-db](https://github.com/yuhonas/free-exercise-db) (Unlicense).

## License

**Proprietary — All Rights Reserved.** See [LICENSE](LICENSE).

---

**Site:** https://nifulislam.github.io/GymGuide/
