# JavaDoc HTML generation (BE-79)

The Java 21 standard doclet produces navigable documentation for the backend's application sources. Use Maven Javadoc Plugin 3.11.2, English locale and UTF-8 for source, generated text and charset. The generator includes private members and enables doclint except missing-comment checks; warnings are retained in the Maven log rather than reported as zero without evidence. It does not execute application code, start a database or read staff credentials.

From `wrinkle-wars-backend`, with Docker Desktop running:

```powershell
powershell -ExecutionPolicy Bypass -File .\generate-javadoc.ps1
```

The script copies `pom.xml` and `src/main` into an isolated temporary directory and runs Maven in the Java 21 image. It checks the generated index and package/class indices, seven representative class links and their destination files, search JavaScript and representative search entries. It copies the validated output to `target/javadoc/` and retains `target/javadoc-maven.log`. No generated files are committed. The Maven invocation is equivalent to:

```text
mvn -B -DskipTests -Dshow=private -Ddoclint=all,-missing -Dencoding=UTF-8 -Ddocencoding=UTF-8 -Dcharset=UTF-8 -Dlocale=en org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc
```

Open `target/javadoc/index.html` in a browser. Use the package and class indices, search for `NotificationService`, and follow the result to its class page. Check member navigation and the `ChallengeResponse` and `PasswordResetController` pages. Record the actual Maven result, warning lines and manual browser result in the issue; static asset checks alone do not prove interactive search works. If JavaDoc reports errors, correct the source documentation before merging, without weakening checks or changing application behavior. Include the generated HTML in the authorized final ZIP at BE-80, after regeneration from the final revision. JavaDoc is Java API documentation, not the generated REST OpenAPI contract; Swagger validation remains a separate BE-80 check.
