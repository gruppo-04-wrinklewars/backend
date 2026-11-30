# Wrinkle Wars V8.0.4 — Registration test compilation fix

## Fixed

In `src/test/java/com/wrinklewars/RegistrationPolicyVersionTest.java`, the local
Mockito `ArgumentCaptor<CardInstance>` was named `instances`, colliding with the
`CardInstanceRepository instances` mock in the same method.

The captor has been renamed `instanceCaptor` and the `verify(instances, ...).save(...)`
call now targets the repository mock, while `instanceCaptor.capture()` collects
all saved card instances. This fixes the two `testCompile` errors reported in V8.0.3.

No production source, API, schema, starter packs, or account credentials changed.

## Verify on Windows PowerShell

From `wrinkle-wars-backend`:

```powershell
.\mvnw.cmd clean test
```

A full Maven build could not be run in the packaging environment because the
Maven wrapper distribution download is unavailable. The fix is localized to
the reported test source; please check the test output on your PC.
