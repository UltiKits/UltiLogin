# Legacy SQLite and chat integration probe

`UltiLogin-2.1.0.db` is the unedited `plugins/UltiTools/sqliteDB/UltiLogin.db` from a clean, loopback-only Paper 1.21.11 build 132 install. It contains one synthetic offline account and no production data. The server used the published [UltiLogin 2.1.0 release](https://github.com/UltiKits/UltiLogin/releases/tag/v2.1.0) and [UltiTools-API 6.3.2 from Maven Central](https://central.sonatype.com/artifact/com.ultikits/UltiTools-API/6.3.2).

| Binary | SHA-256 |
| --- | --- |
| Paper 1.21.11-132 ([Paper Downloads](https://papermc.io/downloads/paper)) | `5ffef465eeeb5f2a3c23a24419d97c51afd7dbb4923ff42df9a3f58bba1ccfba` |
| UltiTools-API 6.3.2 | `0cd24d682882a5fa7f1b6c450d3aefd48fb571a5205f99e1b4537b6fa6392a62` |
| UltiLogin 2.1.0 | `087de37405587f54b0cec5343501fadb11749e3d5f26cadd306d6cb8869c627e` |
| Original SQLite file (12,288 bytes) | `4c49fecb69edc13db6b96cc7303db93651b6cdfe8a468f335828efc14e1e9895` |

To regenerate the sample, set `server-ip=127.0.0.1`, `online-mode=false` and `enforce-secure-profile=false` in a fresh isolated old server, and use the default SQLite backend and command-based registration. Join as `LegacyFixture` and send `/register LocalFixture53 LocalFixture53` over a Minecraft 1.21.11 connection. Wait for registration success, disconnect, stop Paper normally, and copy the closed database with no SQL writes. `LocalFixture53` is a public test value. A regeneration will have different IDs, salt, password hash and timestamps; verify the row with `sqlite3 -readonly -json UltiLogin.db 'SELECT * FROM login_accounts;'` and update the expected fields together with the sample.

The real Paper CI job stages a copy before booting the packaged module with UltiTools-API 7.15.0. It checks all 14 fields via the module's data operator before either client joins, rejects a wrong password, accepts the original password, and observes chat cancellation at both event types and delivery to another player after login. The read-only observer is compiled from `src/test/java` and installed only on this isolated server. Two offline protocol clients join over TCP; neither fakes event dispatch nor mutates authentication state directly.

Run `ULTITOOLS_ACCEPT_MOJANG_EULA=true mvn -B verify -Dit.test=LegacyAccountPaperIT` from the repository root with JDK 25. The probe downloads and verifies the pinned Paper JAR by default, or uses the same digest-checked binary from `ULTILOGIN_PAPER_JAR`. The protocol client uses the published, test-scoped MCProtocolLib 26.3-4 from OpenCollab.
