# Sync to server: protocol

Financisto can send a copy of its database, and every later change, to a server you run.
Sync goes one way: the phone is the only writer, and the server keeps a read-only copy, for
example so that an assistant can read your accounts. Nothing about any particular server is
built into the app: you enter the server's address in **Settings → Sync to server**, and the
app learns everything else from the server.

## Discovery

`GET <server>/.well-known/financisto-sync` (no authentication) returns:

```json
{
  "issuer": "https://auth.example.com",
  "client_id": "financisto",
  "scope": "offline_access",
  "resource": "https://finance.example.com"
}
```

| Field | Meaning |
| --- | --- |
| `issuer` | The OAuth 2.0 / OpenID Connect issuer. The app reads `<issuer>/.well-known/openid-configuration` for the authorization and token endpoints, and requires its `issuer` to match. |
| `client_id` | A public client (no secret) registered with the issuer. Its redirect URI is `<applicationId>:/oauth2redirect`, for this app `ru.orangesoftware.financisto:/oauth2redirect`. |
| `scope` | Optional, default `offline_access`. It must give the app a refresh token. |
| `resource` | Optional. Sent as the RFC 8707 `resource` parameter in the authorization, code and refresh requests, so that the access token's audience is this server. |

The server address, the issuer and both endpoints must be `https` (loopback addresses are
allowed for testing).

## Sign-in

Authorization code with PKCE (S256), in the browser, as RFC 8252 describes for native apps. The
app checks `state`, and `iss` when the issuer returns it (RFC 9207). It keeps the refresh
token, encrypted with a key held in the Android Keystore, and uses it to get access tokens in
the background. A refresh token that comes back rotated replaces the old one. If the issuer
refuses the refresh token (`invalid_grant`), sync stops, and the app asks the user to sign in
again.

Every API request carries `Authorization: Bearer <access token>`. The server (or a proxy in
front of it) must check that token: its signature, issuer, audience and expiry, and who it was
issued to.

## The log

While sync is on, SQLite triggers record the key of every changed row in a `sync_log` table,
in the same transaction as the change. Each entry has a sequence number (`seq`) that only
increases. The sync job reads the log, merges entries with the same key, and sends the rows
those keys now have.

Synced tables and their keys:

| Table | Key |
| --- | --- |
| `account`, `attributes`, `budget`, `category`, `currency`, `locations`, `project`, `transactions`, `payee`, `sms_template`, `split` | `_id` |
| `category_attribute` | `category_id` |
| `transaction_attribute` | `transaction_id` |
| `ccard_closing_date` | `account_id` |
| `currency_exchange_rate` | `from_currency_id`, `to_currency_id`, `rate_date` |

A key can match several rows (all the attributes of one transaction, for example). For each
key a change lists every row that now has it, so applying it means: delete the rows with that
key, then insert the listed rows. A deleted row is a change with no rows.

`running_balance` is not sent: it is derived from transactions, and the app rewrites it in
bulk. A server that needs it (the views `v_all_transactions` and
`v_blotter_for_account_with_splits` read it) recalculates it for the accounts a batch touched,
as the running sum of each account's transactions ordered by `datetime`, then `_id`.

## Epochs and the full copy

An epoch is a random id the app chooses. It starts a new one, and sends a full copy, when sync
is first switched on, after a backup is restored, after a database upgrade, when its triggers
were found missing, when the log grows past 100,000 entries, whenever the server asks, and when
the server's status shows it does not hold the app's epoch.

`PUT <server>/v1/snapshot?epoch=<id>&schema=<db version>&seq=<n>&device=<id>[&takeover=1]` with a gzipped SQLite
database (`Content-Type: application/gzip`). The copy is taken with `VACUUM INTO`, and `seq`
is the last log entry it includes; the log table and triggers are removed from it. The server
replaces its copy with this one and answers:

```json
{"epoch": "<id>", "seq": <n>}
```

## One writer

`device` is a random id for this installation of the app, kept until the app's data is cleared
and never backed up. The server records which device owns its copy and refuses a full copy or
batch from any other one with `409 Conflict` and `{"error": "another_device"}`. The app then
stops syncing (and logging) and asks the user to sign in again. The first full copy after a
sign-in carries `takeover=1`, which the server accepts from any device: signing in is how a new
phone takes over. Without this, two signed-in installations would keep replacing each other's
copy.

## Status

`GET <server>/v1/status` answers the server's position, `{"epoch", "schema", "seq", "device"}`,
or `{}` when it holds no copy. The app asks every six hours, and on **Sync now**, even with
nothing to send: if the server lost its copy or holds another epoch (it was restored from a
backup or reset), the app sends a full copy. This also keeps the refresh token in use.

## Batches

`POST <server>/v1/batch` with `Content-Type: application/json`:

```json
{
  "epoch": "4b6c…",
  "schema": 217,
  "device": "9f1c…",
  "base": 1040,
  "seq": 1057,
  "changes": [
    {"table": "transactions", "key": {"_id": 812},
     "rows": [{"_id": 812, "from_account_id": 3, "from_amount": -45000, "…": "…"}]},
    {"table": "transaction_attribute", "key": {"transaction_id": 812}, "rows": []}
  ]
}
```

`base` is the position the server confirmed last, `seq` the last log entry in this batch.
Values are JSON numbers, strings and `null`; a blob would be `{"base64": "…"}`.

The server:

- applies the batch in one transaction and answers `{"epoch": "<id>", "seq": <seq>}` if
  `epoch` and `schema` match its copy and `base` is at or before the position it holds. A
  `base` before it means the answer to an earlier batch was lost and the app sent it again
  with more; since a change holds the current rows of its key, applying it again is safe;
- answers the same, without applying anything, if it already holds `seq` or later in this
  epoch (a retried batch);
- answers `409` with `another_device` as above;
- otherwise (a gap, another epoch or schema, rows its copy cannot take) answers
  `409 Conflict`. The app then starts a new epoch and sends a full copy;
- answers `500` if it could not store the result; the app retries the same batch later.

The app reads a page of the log and the rows it names in one read transaction, so a batch is
a consistent picture of the database at that moment (a change spanning more than one page of
the log arrives over consecutive batches). It deletes log entries up to `seq` once the server
has confirmed them. A new epoch is recorded before the log is cleared, so a crash between the
two never loses changes. Answers larger than 1 MiB are refused.

## When the app syncs

About five seconds after a change is noticed: while a screen is open the app checks the log
every ten seconds, whenever a screen is paused and when it goes to the background. There is
also a run every 15 minutes, for changes made without any screen open. Each run needs a
network connection and retries with a back-off after a failure; **Sync now** replaces a run
that is waiting out its back-off.
