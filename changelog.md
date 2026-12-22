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
