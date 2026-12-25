## 0.8.1

Type-check the classes that call google-cloud-storage at compile time, so an upgrade that removes or renames a method there
fails the build instead of failing at runtime. No runtime change.

## 0.8.0

Use micronaut-utility-beans 3.0.3 (micronaut-security-utils 4.1.0): a request whose token arrives while a cold instance
is still loading the published key set waits for it instead of being rejected with 401. Start from a JDK AOT cache
trained at deploy time and compile with C1 only, so a cold instance is ready in about half the time without a burst of
compilation memory.

## 0.7.0

Upgrade to Micronaut platform 5.2.11 and Gradle 9.9.4, and run controllers on virtual threads
(`thread-selection: AUTO`), so a slow downstream call no longer holds up other requests on the instance. Libraries
aligned with the platform: micronaut-utility-beans 3.0.1. Upgraded google-auth-library-oauth2-http 1.61.0 and
google-cloud-storage 2.82.0. Pinned gson 2.15.0 on both the compile and runtime classpaths.

## 0.6.0

Trust only auth's published key set for access tokens (micronaut-utility-beans 3.0.0): tokens signed with the former
shared HS512 key are refused, and the key set loads at startup and refreshes in the background, so requests never fetch
keys themselves.

## 0.5.0

Verify access tokens with the shared `TokenVerifier` (micronaut-utility-beans 2.3.0): RS256 tokens signed by a key in
auth's published key set are accepted alongside legacy HS512 tokens, which still need `signingKey`.

## 0.4.0

Update dependencies and secure the /object endpoint

## 0.3.0

Upgrade to Micronaut 5.0.0, Java 25, Gradle 9.x shadow plugin, and updated dependencies.

## 0.2.0

Enable multi-tenancy. Bucket name is now derived from the tenant claim in the JWT token, allowing tenant-specific data isolation.

## 0.1.0

Initial release of the bucket service.
