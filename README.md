<p align="center"><a href="https://www.tincomply.com/help-center/api"><img src="https://raw.githubusercontent.com/TINComply/tincomply-java/main/assets/header.svg" alt="TIN Comply Java library: IRS TIN matching, EIN lookup, sanctions screening and address validation" width="100%"></a></p>

<p align="center">
  <a href="https://central.sonatype.com/artifact/com.tincomply/tincomply"><img src="https://img.shields.io/maven-central/v/com.tincomply/tincomply?label=Maven%20Central&color=008496&logo=apachemaven&logoColor=white" alt="Maven Central version"></a>
  <a href="https://github.com/TINComply/tincomply-java/actions/workflows/tests.yml"><img src="https://github.com/TINComply/tincomply-java/actions/workflows/tests.yml/badge.svg" alt="Tests"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-29D96B" alt="MIT license"></a>
</p>

# TIN Comply for Java

Official Java client for the [TIN Comply API](https://www.tincomply.com/help-center/api): IRS TIN and name matching, EIN lookup, sanctions and watchlist screening, address validation, and provider and carrier checks.

No dependencies. Java 11 or later.

Maven:

```xml
<dependency>
  <groupId>com.tincomply</groupId>
  <artifactId>tincomply</artifactId>
  <version>0.1.2</version>
</dependency>
```

Gradle:

```groovy
implementation 'com.tincomply:tincomply:0.1.2'
```

## Use

Create an API key in the TIN Comply portal under **Admin > API Key Management** and put it in the `TINCOMPLY_API_KEY` environment variable.

```java
import com.tincomply.TinComplyClient;
import java.util.Map;

public class Example {
    public static void main(String[] args) {
        TinComplyClient client = new TinComplyClient(); // reads TINCOMPLY_API_KEY
        Map<String, Object> response = client.tinMatch("13-0871985", "International Business Machines Corp");

        Map<?, ?> irs = (Map<?, ?>) response.get("irsTinNameMatchingResult");
        System.out.println(irs.get("message"));
        System.out.println("Match: " + TinComplyClient.irsMatch(response));
    }
}
```

Every method returns the API's JSON response as a `Map<String, Object>`. Objects are maps, arrays are lists, whole numbers are `Long`. The client is safe to share between threads.

| Method | What it does |
|---|---|
| `tinMatch(tin, name)` | IRS TIN and name matching |
| `companyNameByEin(tin)` | The company name registered to an EIN |
| `einByCompanyName(name)` | Candidate companies, with masked EINs, for a name |
| `revealEin(id, resultId)` | The full EIN of one candidate |
| `validateAddress(address)` | USPS address validation; pass one line, or a map of the parts |
| `companyDetails(name, address)` | Company details by name, address or both |
| `screenSanctions(name)` | OFAC SDN and 330+ other sanctions and watchlists |
| `validateGiin(giin)` | FATCA GIIN validation |
| `validateLei(lei)` | Legal Entity Identifier validation |
| `npiLookup(npi, name)` | NPI registry lookup |
| `medicareEnrollment(npi)` | Medicare enrollment and opt-out status |
| `carrier(dot)` | FMCSA motor carrier verification |
| `validate(fields, services...)` | Several services in one check |
| `requestDetails(id)` | A check you already ran |
| `history(page, count, search, includeApi)` | Past checks, newest first |
| `status()`, `serviceStatus(service)` | Service status, no key needed |

## Several services in one check

```java
Map<String, Object> response = client.validate(
        Map.of("tin", "13-0871985", "name", "International Business Machines Corp"),
        "irs-tin-name-matching", "list-sanctions");
```

## When a result is not ready

If a source such as the IRS is unavailable, the result comes back with `completed` false and TIN Comply retries it. Keep the id and ask again later.

```java
if (!TinComplyClient.isComplete(response)) {
    try {
        response = client.waitForResult((String) response.get("id"), Duration.ofMinutes(5), Duration.ofSeconds(5));
    } catch (ResultPendingException e) {
        // still waiting on e.getPending(); try again later with the same id
    }
}
```

## Errors

All errors are unchecked and extend `TinComplyException`.

| Situation | Exception |
|---|---|
| The API answered with an error status | `ApiException`, with `getStatus()` (400 invalid request, 401 key problem, 404 id not found) and, for a 400, the problems by field in `getErrors()` |
| API unreachable or timed out | `ConnectionException` |
| `waitForResult` ran out of time | `ResultPendingException` |

## Tests

```sh
mvn test
```

The tests run against a local stub server and never call the real API.

## Other languages

| Language | Repository | Install |
|---|---|---|
| Python | [tincomply-python](https://github.com/TINComply/tincomply-python) | `pip install tincomply` |
| JavaScript and TypeScript | [tincomply-node](https://github.com/TINComply/tincomply-node) | `npm install tincomply` |
| .NET | [tincomply-dotnet](https://github.com/TINComply/tincomply-dotnet) | `dotnet add package TinComply` |
| Go | [tincomply-go](https://github.com/TINComply/tincomply-go) | `go get github.com/TINComply/tincomply-go` |
| PHP | [tincomply-php](https://github.com/TINComply/tincomply-php) | `composer require tincomply/tincomply` |

Examples in ten languages, recipes for complete tasks and the OpenAPI description are in [TINComply/tincomply-api-examples](https://github.com/TINComply/tincomply-api-examples).

## Help

- API reference: https://www.tincomply.com/help-center/api
- Get an API key: https://www.tincomply.com/signup
- Service status: https://www.tincomply.com/status
- Questions: dev@tincomply.com
- Bugs in this library: [open an issue](https://github.com/TINComply/tincomply-java/issues)

## License

[MIT](LICENSE)
