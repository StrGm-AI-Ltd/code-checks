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
- a parameter or a header is missing.

Fix the request before sending it again.

### unsupported-version

Code `UNSUPPORTED_VERSION`. The checks component doesn't support the minor version that the request's `Checks-Version`
header names. `supported_versions` lists the ones that it does. Send a version from that list, or use a newer service.

### digest-mismatch

Code `DIGEST_MISMATCH`. An uploaded archive doesn't match its `Repr-Digest` header, or the digest (the hash that names
its exact content) that the score's request declared for it. The archive may have been cut short on the way. Send it
again.

### archive-refused

Code `ARCHIVE_REFUSED`. An archive holds an entry that the sandbox API's rules for an archive refuse. Examples are a
path that leaves the archive's root, a device, or a setuid file. The checks component checks every entry before it keeps
any, so nothing was kept.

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

## 409: not now

### idempotency-key-in-use

Code `IDEMPOTENCY_KEY_IN_USE`. A request with the same idempotency key hasn't finished yet. Wait, then send it again.

### score-not-pending

Code `SCORE_NOT_PENDING`. The score has left PENDING, so it takes no other archive. A repeat of an archive that it
already has succeeds instead.

## 413: too large

### payload-too-large

Code `PAYLOAD_TOO_LARGE`. The body is larger than the checks component's configured limit for the operation.
The `max_body_bytes` field gives the limit, in bytes.

## 422: valid, but not possible

### idempotency-key-reused

Code `IDEMPOTENCY_KEY_REUSED`. The idempotency key came before with another body. A retry must send the same body as
the first request. A new request needs a new key.

### scoring-method-unknown

Code `SCORING_METHOD_UNKNOWN`. No installed scoring method has the request's name and version.

### host-not-allowed

Code `HOST_NOT_ALLOWED`. The score's allowlist (the hosts that a check may reach) names a host that a check may not
reach. That's the host machine, a loopback address (the machine's own), a link-local or private address, or a host
outside the operator's configured ceiling. `field` names the rule.

### archive-not-declared

Code `ARCHIVE_NOT_DECLARED`. The score's request declared no such archive, so the score doesn't take it.

## 429: too many

### rate-limited

Code `RATE_LIMITED`. The caller sends requests too fast. A request with a working key counts only against that key.
Requests without a working key share one limit of their own, so a key guesser can't slow a client. Try again after the
seconds that the `Retry-After` header gives.

## 500: the checks component

### internal-error

Code `INTERNAL_ERROR`. Something failed that the checks component didn't expect. It logs the cause, and the response
leaks none of its details.
