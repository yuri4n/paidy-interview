# Forex

Proxy in front of One-Frame. Rates served from an in-process `Ref` that a
background fiber refills every 4 min. 72 pairs/call × 360 calls/day fits the
1000-call cap.

## Run

```shell
cp example.env .env          # set ONE_FRAME_TOKEN
sbt Docker/stage
docker compose --env-file .env up --build
```

API on `http://localhost:8081`. Bruno collection in [bruno/](bruno).

## My Solution

```
GET /rates ──▶ Program.get ──▶ Ref.get
                                  ▲
                                  │ Ref.set (every 4 min)
                          refresh fiber ──▶ OneFrame ──▶ One-Frame
```

`Program` owns the `Ref` and forks the refresher. Reads never hit the
network.

### Known limitations

- **One replica only.** Each replica runs its own refresher; two is fine
  (720/day), more breaks the budget.
- **`USD→USD` returns 500.** Identity pairs aren't in the cache. Easy
  short-circuit in `Program.get` if needed.
- **Timestamp is fetch time, not One-Frame's.** Decoder skips
  `time_stamp`; the refresh interval bounds staleness anyway.
- **Stale-on-failure is silent.** Bad token / upstream down → keep last
  rates, log a warning. Caller can't tell.
- **Errors come out as 500.** No error-handler middleware;
  `Sync.fromEither` throws and blaze defaults to 500.
- **Bad token looks like a decode error.** One-Frame returns 200 with
  `{"error":"Forbidden"}`, so it surfaces as `DecodeFailure`.

### Alternatives considered

**1. Simple cache (shipped).** In-process `Ref` + fiber. No infra, no
network on reads. Doesn't scale past one replica.

**2. Independent updater.** Refresher as its own service writing to
Redis/Postgres; API is a stateless read-through. Scales horizontally;
adds a service, a network hop, and a new SPOF.

**3. Leader election.** Keep the in-process cache, but only the leader
refreshes (k8s lease / Postgres row lock / …) and publishes to followers.
Fast read path, but adds coordination and a follower cold-start problem.

(1) for the take-home. (2) once you actually need to scale. (3) if you
already run a coordination service.
