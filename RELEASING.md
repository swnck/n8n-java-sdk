# Releasing to Maven Central

Releases go through the [Central Portal](https://central.sonatype.com) (the old OSSRH / `s01.oss.sonatype.org` is shut down). Publishing is configured in `build.gradle` with the `com.vanniktech.maven.publish` plugin.

## One-time setup

1. **Account and namespace.** Sign in at <https://central.sonatype.com>, add the namespace `dev.swnck` and verify it. For a `dev.swnck` group id this means proving you own `swnck.dev`, usually with a DNS TXT record the portal shows you. If you cannot control that domain, switch the group id in `build.gradle` to `io.github.<your-user>` and verify it through GitHub.
2. **User token.** In the portal: *Account → Generate User Token*. This gives you a username and password for publishing. They are not your login.
3. **GPG key.** Central requires signed artifacts.
   ```bash
   gpg --full-generate-key
   gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
   gpg --export-secret-keys --armor <KEY_ID>      # contents go into signingInMemoryKey
   ```
4. **Credentials** in `~/.gradle/gradle.properties` (never in the repository):
   ```properties
   mavenCentralUsername=<token username>
   mavenCentralPassword=<token password>
   signingInMemoryKey=<armored key, newlines replaced by \n>
   signingInMemoryKeyId=<last 8 chars of the key id>
   signingInMemoryKeyPassword=<key passphrase>
   ```
5. **Project metadata.** Replace `YOUR_GITHUB_USER` in the `pom` block of `build.gradle` with the real repository owner, and adjust developer name and email if you want them listed.

## Each release

1. Set `version` in `build.gradle` (release versions only, no `-SNAPSHOT`) and update the version in `README.md`.
2. Run the tests: `./gradlew test`
3. Publish:
   ```bash
   ./gradlew publishToMavenCentral              # uploads, you click "Publish" in the portal
   ./gradlew publishAndReleaseToMavenCentral    # uploads and releases automatically
   ```
4. Tag the release: `git tag v0.1.0 && git push --tags`.

Maven Central releases cannot be deleted or changed afterwards. The artifact usually shows up on Central within minutes to an hour and on [mvnrepository.com](https://mvnrepository.com) shortly after. There is no separate upload to mvnrepository.

Without `signingInMemoryKey` set, the build still works but skips signing, so local builds and `publishToMavenLocal` need no keys.
