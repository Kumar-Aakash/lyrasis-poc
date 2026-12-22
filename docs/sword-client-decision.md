# Package C: which SWORD 2.0 client to use in VIVO

Epic 0 of TechSpec V1 v0.6 asks for a "JavaClient2.0 dependency proof; manual Service Document
+ deposit against a test IR". This is what the spike in `c-vivo-spike/` found. All facts below
were measured on this machine on 2026-12-18 against the local DSpace 9.5 container, except
where a line says it was read from Maven Central.

## JavaClient2.0 does work against DSpace 9.5

- It is on Maven Central as `org.swordapp:sword2-client:0.9.3` (Apache-2.0), so no vendoring or
  JitPack is needed. It is the only version there, published in 2017, and compiled for Java 6
  (read from Maven Central and the jar's class files).
- With it, the spike read the Service Document and made a full deposit (Atom entry with Dublin
  Core, then the PDF, then complete). Live check: "Epic 0 JavaClient2.0 deposit against the
  local DSpace".
- The spec's own sample (EntryPart and file in one Deposit) is sent as a multipart request,
  which DSpace 9.5 refuses with HTTP 405. See `gap-notes/V1-multipart-refused.md`.

## What it brings with it

Built with `mvn -Pjavaclient2 package`, the runtime dependencies come to **43 jars, about
19.4 MB** (`target/lib`, counted with `ls | wc -l` and `du -sk`). Among them:

| Library | Version | Why it matters |
|---|---|---|
| log4j | 1.2.15 | log4j 1.x is end of life |
| commons-httpclient | 3.1 | end of life, replaced by HttpComponents |
| Apache Abdera | 1.1.1 | project retired |
| Jena (via foresite) | 2.5.5 | old Jena alongside VIVO's own Jena |
| lucene-core | 2.2.0 | very old Lucene on the VIVO classpath |
| xercesImpl, xalan | 2.8.0, 2.7.0 | old XML parsers that can replace the JDK's |
| junit, servlet-api | 4.4, 2.4 | declared without a test or provided scope |

Whether these clash with VIVO's own dependencies was **not** tested; there is no VIVO build in
this POC. It needs a check in a real VIVO `api` module build before choosing this route.

## The spike's default: a small client on the JDK

`SwordV2ClientAdapter` does the same three requests with `java.net.http` and JAXP only, so the
default build has **no runtime dependencies** (the spike jar is about 71 KB). It sits behind the
`SwordProtocolAdapter` interface the spec asks for, next to:

- `JavaClient2Adapter`, the same flow on JavaClient2.0, built only with `-Pjavaclient2`;
- `SwordV3ClientAdapter`, which throws `UnsupportedOperationException` until SWORD 3.0 is
  built.

Both 2.0 adapters passed the same live deposit. The XML parser refuses DOCTYPE declarations,
so a hostile server cannot use external entities.

## Suggestion for the full build

Keep the adapter interface and offer both: the JDK client as the default (no new libraries in
VIVO), and JavaClient2.0 as the option the spec names, if the VIVO committers prefer a shared
library. This is for Lyrasis and the VIVO committers to decide.
