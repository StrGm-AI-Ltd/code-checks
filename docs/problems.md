# The checks API's problems

Every error that the checks API returns has the same body: RFC 9457's problem details. The checks component serves this
at `/docs/problems.md`, so it matches the version that runs, and it works without the internet.

- `type` names the problem with a tag URI that never changes, such as
  `tag:strgm-ai.com,2026:code-checks:problem:invalid-request`. Its last part is a section below.
- `code` names the same problem for a program, such as `INVALID_REQUEST`.
- `title` never changes from one occurrence to the next. `detail` says what went wrong this time. It never holds a
  check's output or a file's content.
- `field` names the field, parameter or header that the request got wrong, when one is to blame.

A new code may arrive in a minor version. The checks component sends it only to a client that names that version in its
`Checks-Version` header. A client that still meets a code that it doesn't know treats it by its HTTP status.

## 400: the request is wrong

### invalid-request

Code `INVALID_REQUEST`. The request breaks one of the document's rules:
- a field's value is outside its rules, a field is unknown, or an enum's value is unknown;
- the body can't be read;
- a parameter has the wrong type;
- a parameter or a header is missing;
- a check that asks for the check files is FULL. `field` names the check's disclosure;
- a check asks for the check files in a score that declares none, or the score declares check files that no check
  asks for. `field` names the check's `check_files`, or the declared archive;
- a check's image doesn't name its registry as its first part. `field` names the image;
- a value is above the schema's maximum, such as a time limit over 48 hours.

Fix the request before sending it again.

### unsupported-version

Code `UNSUPPORTED_VERSION`. The checks component doesn't support the minor version that the request's `Checks-Version`
header names. `supported_versions` lists the ones that it does. Send a version from that list, or use a newer checks
component.

### score-needs-newer-version

Code `SCORE_NEEDS_NEWER_VERSION`. A newer minor version created the score, and the request names an older one. The
checks component never leaves out what the older version doesn't know, because the score would then mislead. A read,
a cancel and an upload of that score all get it, before anything changes. A list still shows the score's summary,
whose fields every version has. Send the version that `detail` names, or a newer one.

### digest-mismatch

Code `DIGEST_MISMATCH`. An uploaded archive doesn't match its `Repr-Digest` header, or the digest or the size that the
score's request declared for it. The digest is the hash that names the archive's exact content. One cause is a file
that changed after the client computed its digest. Before the score's `archives_due_at`, the score stays PENDING, so
the client may send the declared archive again. After it, a score with no upload open fails with INPUTS_NOT_RECEIVED.

### archive-refused

Code `ARCHIVE_REFUSED`. An archive holds an entry that the sandbox API's rules for an archive refuse. Examples are a
path that leaves the archive's root, a device, or a setuid file. An archive also gets this code when it goes over the
configured bounds once unpacked: its size, or its number of entries. Check files hold at most 100,000 entries, the
sandbox API's limit for read-only files.

The checks component checks every entry before it keeps any, so nothing was kept. The score fails at once, with the
reason ARCHIVE_REFUSED, because no other archive can match the digest that its request declared. Ask for a new score,
with an archive that the rules take. `detail` never quotes a path or a name from the archive, because the archive's
author chose them.

## 401: the key

### unauthorized

Code `UNAUTHORIZED`. The request has no key, or a key that doesn't work. Send the client's key in the
`Authorization` header, as `Bearer` and the key.

## 404: nothing has this address

### not-found

Code `NOT_FOUND`. No operation has this path.

### score-not-found

Code `SCORE_NOT_FOUND`. No score of the calling client has this id. Another client's score answers this too, so a
client can't learn which ids exist.

## 405, 406 and 415: the method and the media types

### method-not-allowed

Code `METHOD_NOT_ALLOWED`. The path exists, but not with this method. The `Allow` header lists the methods that it
takes.

### not-acceptable

Code `NOT_ACCEPTABLE`. The request's `Accept` header allows none of the media types that the operation returns.

### unsupported-media-type

Code `UNSUPPORTED_MEDIA_TYPE`. The body's media type isn't the one that the operation takes.

## 408: the body stopped

### request-timeout

Code `REQUEST_TIMEOUT`. The request's body sent no byte for the checks component's idle time, or didn't arrive
whole within the configured time for one request body. The API's overview defines both. The checks
component closed the connection and kept nothing of the body. If the body stopped, send the request again. For an
upload, a new upload of the archive starts at once. If the whole body took too long, a repeat over the same link
takes as long. Send a smaller body, or ask the operator for a longer time.

## 409: not now

### idempotency-key-in-use

Code `IDEMPOTENCY_KEY_IN_USE`. A request with the same idempotency key hasn't finished yet. Wait, then send it again.

### uploads-closed

Code `UPLOADS_CLOSED`. The score has ended, or its `archives_due_at` passed before the upload started, so it takes no
other upload. A repeat of an archive that it already received succeeds instead.

## 413: too large

### payload-too-large

Code `PAYLOAD_TOO_LARGE`. The body is larger than the checks component's configured limit for the operation.
The `max_body_bytes` field gives the limit, in bytes. By default, a JSON body's limit is 16 MiB, and an upload's
limit is 2 GiB.

## 422: valid, but not possible

### idempotency-key-reused

Code `IDEMPOTENCY_KEY_REUSED`. The idempotency key came before with another body. A retry must send the same body as
the first request. A new request needs a new key.

### scoring-method-unknown

Code `SCORING_METHOD_UNKNOWN`. No installed scoring method has the request's name and version.
`GET /scoring-methods` lists the installed methods, each with its name and version.

### host-not-allowed

Code `HOST_NOT_ALLOWED`. A check's allowlist (the hosts that the check may reach) names a host that the check may not
reach. That's the host machine, a loopback address (the machine's own), a link-local, private, multicast or unspecified
address, or a name made only of digits. It's also any host that no entry of the operator's configured ceiling names
exactly. Without a ceiling, no host is allowed. `field` names the rule.

### image-not-allowed

Code `IMAGE_NOT_ALLOWED`. A check's image comes from a registry that no entry of the operator's configured ceiling of
registries names exactly. The registry is the reference's first part. Without that ceiling, no check starts. `field`
names the check's image.

### limit-too-high

Code `LIMIT_TOO_HIGH`. A check asks for more than the operator's configured maximum: a limit or its time limit.
`field` names it, and `limit` gives the maximum in that field's unit. A limit without a configured maximum
takes its default as its maximum.

### archive-not-declared

Code `ARCHIVE_NOT_DECLARED`. The score's request declared no such archive, so the score doesn't take it.

### archive-too-large

Code `ARCHIVE_TOO_LARGE`. A declared size passes a limit that no wait can change:
- an archive is over the upload's limit;
- a score's archives are over the client's whole byte quota;
- a score's archives are over the store's size.

`field` names the size, and `limit_bytes` gives the limit. A retry with the same sizes fails until the operator raises
that limit.

## 429: too many

### rate-limited

Code `RATE_LIMITED`. The caller is over one of its limits:
- it sends more requests a second than its limit, 10 by default;
- it has more waits for a score open at once than its cap, 16 by default;
- it has more uploads open than its cap, 4 by default;
- it has more JSON bodies arriving at once than its cap, 4 by default.

A request with a working key counts against its client, whichever of the client's keys it uses. Requests without a
working key share one limit of their own, so a key guesser can't use up a client's limit. It can still hold connections:
the checks API has no cap on them, and only its loopback address limits who connects. Try again after the seconds that
the `Retry-After` header gives.

### quota-exceeded

Code `QUOTA_EXCEEDED`. A new score would take the client over a configured quota: its number of unfinished scores, or
the declared bytes of their archives. A later retry may pass. Archives that the whole byte quota can't hold get
`ARCHIVE_TOO_LARGE` instead. A score's reserved bytes are freed when its archives are deleted, after the score ends and
its open uploads end. So try again after a score has ended, or after the seconds that the `Retry-After` header gives.

## 431: the headers are too large

### request-headers-too-large

Code `REQUEST_HEADERS_TOO_LARGE`. The request's line and headers hold more than 16 KiB. The checks component refused
the request before it read the body, and closed the connection. Send fewer or shorter headers.

## 503: the store is full

### store-full

Code `STORE_FULL`. The store's volume has less free space than a new score's declared bytes need, although the
configured sizes add up. It holds for every client. Try again after the seconds that the `Retry-After` header gives.

## 500: the checks component

### internal-error

Code `INTERNAL_ERROR`. Something failed that the checks component didn't expect. It logs the cause, and the response
leaks none of its details.
