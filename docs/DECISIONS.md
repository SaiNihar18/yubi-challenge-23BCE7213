# Decisions

Each entry: what was chosen and why.

## D1. Java 21 and Spring Boot 3.5.16
Java 21 is the long-term support release the plan asks for. 3.5.16 is the newest 3.5 patch on Maven
Central at project start. The Enforcer plugin rejects other Java major versions, so every machine
and CI build the same way.

## D2. Pinned versions
The Boot parent pins libraries and most plugins. The Enforcer and JaCoCo plugins are pinned in
`pom.xml`. The wrapper pins Maven 3.9.16 and checks the SHA-256 of the download. The Enforcer rule
`[21,22)` is not a dependency range. It only states which toolchain is allowed.

## D3. Tests in `tests/`
The assignment requires a top-level `tests/` folder, so `pom.xml` overrides the Maven default.

## D4. LF line endings
`.gitattributes` forces LF (except `.cmd` files). Without it, a Windows checkout could give `mvnw`
CRLF endings, and the script would fail inside a Linux container.

## D5. Coverage check covers core packages only
The 80% line coverage rule applies to the pure core packages, where the financial math lives.
