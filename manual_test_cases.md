# Manual End-to-End Test Cases for PR #5

## Changes Overview
This PR fixes issues with DNS lookups in `RegistryDNS`, specifically addressing CNAME chaining where intermediate records were missing in the response. It also improves error handling when upstream DNS lookups fail or return null.

## Test Environment Setup
1.  **Hadoop Cluster**: Ensure a Hadoop cluster is running with YARN Registry DNS enabled.
    *   Configuration `hadoop.registry.dns.enabled` should be `true`.
    *   Note the IP address and port (default 5335) of the Registry DNS server.
2.  **DNS Tools**: Ensure `dig` and `nslookup` are installed on the client machine.
3.  **Upstream DNS**: The environment should have access to an upstream DNS server that can resolve external domains (e.g., `8.8.8.8` or internal DNS).

## Test Cases

### Scenario 1: Basic A Record Lookup
**Objective**: Verify that basic DNS resolution for existing records still works.
**Pre-requisites**: A registered service in YARN Registry or a valid external domain.

**Steps**:
1.  Query an A record for a known service or external domain using `dig`.
    ```bash
    dig @<registry-dns-ip> -p <registry-dns-port> <domain-name> A
    ```
    *Example*: `dig @localhost -p 5335 google.com A`

**Expected Result**:
*   The command should return an `ANSWER SECTION` with the A record(s) (IP address).
*   `status` should be `NOERROR`.

---

### Scenario 2: CNAME Chaining (The Fix)
**Objective**: Verify that the DNS server correctly follows and returns a chain of CNAME records.
**Pre-requisites**: A domain that resolves via multiple CNAMEs.
*   *Example Chain*: `repo.maven.apache.org` -> `repo.apache.maven.org` -> `maven.map.fastly.net` -> A records.

**Steps**:
1.  Query the A record for the start of the CNAME chain.
    ```bash
    dig @<registry-dns-ip> -p <registry-dns-port> repo.maven.apache.org A
    ```
    *Alternatively use nslookup*:
    ```bash
    nslookup -port=<registry-dns-port> repo.maven.apache.org <registry-dns-ip>
    ```

**Expected Result**:
*   The response should contain the **full chain** of CNAMEs in the Answer section (or Authority section depending on `dig` output format, but typically Answer).
*   It must eventually resolve to an A record (IP address).
*   **Crucially**, intermediate CNAMEs (e.g., `repo.apache.maven.org`) should be present.
*   `status` should be `NOERROR`.

**Failure Condition (Regression/Before Fix)**:
*   Only the first CNAME is returned, or the final A record is missing, or an error like `NXDOMAIN` is returned if the server fails to chase the chain.

---

### Scenario 3: Non-Existent Domain (NXDOMAIN)
**Objective**: Verify that the server correctly returns NXDOMAIN for domains that do not exist.
**Pre-requisites**: None.

**Steps**:
1.  Query a random, non-existent domain.
    ```bash
    dig @<registry-dns-ip> -p <registry-dns-port> non.existent.domain.test A
    ```

**Expected Result**:
*   `status` should be `NXDOMAIN`.
*   No IP address in the Answer section.
*   The server should **not** crash or throw a NullPointerException in the logs.

---

### Scenario 4: Upstream DNS Failure / Timeout
**Objective**: Verify that the server handles upstream failures gracefully without crashing.
**Pre-requisites**: If possible, configure the upstream DNS to a non-responsive IP or blocked port (simulated). Or use a domain that is known to time out.

**Steps**:
1.  Query a domain that requires upstream lookup when upstream is unavailable.
    ```bash
    dig @<registry-dns-ip> -p <registry-dns-port> google.com A
    ```

**Expected Result**:
*   The request might time out or return `SERVFAIL` (or `NXDOMAIN` depending on implementation specifics of timeout handling).
*   **Key Verification**: Check the Registry DNS server logs. There should be a warning or error logged (e.g., `Failed to lookup`), but **no** `NullPointerException` or server crash.

---

### Scenario 5: No Data (NOERROR but no answers)
**Objective**: Verify handling of domains that exist but have no records of the requested type.
**Pre-requisites**: A domain with A records but no CNAME, or vice versa.

**Steps**:
1.  Query a CNAME for a domain that only has A records.
    ```bash
    dig @<registry-dns-ip> -p <registry-dns-port> google.com CNAME
    ```

**Expected Result**:
*   `status` should be `NOERROR` (since the name exists).
*   The Answer section should be empty (no CNAME record).
*   Authority section might contain SOA.

---

## Verification of Automated Tests
Run the project's unit tests to ensure no regressions.

```bash
mvn -f hadoop-common-project/hadoop-registry/pom.xml test -Dtest=TestRegistryDNS
```

**Expected Result**:
*   All tests should pass.
