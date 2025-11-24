# Guide: Testing Kerberos Authentication for NodeManager

This guide provides a comprehensive approach to testing and verifying Kerberos authentication for the Hadoop YARN NodeManager.

## 1. Prerequisites

Before you begin, ensure the following prerequisites are met:

* **Kerberos is enabled:** Your Hadoop cluster must be configured to use Kerberos for authentication. This is typically done in `core-site.xml` and the service-specific configuration files (`yarn-site.xml`, `hdfs-site.xml`, etc.).
* **NodeManager principal and keytab:** The NodeManager requires its own Kerberos principal and a corresponding keytab file.
    * The principal is typically in the format `nm/<hostname>@<REALM>`.
    * The keytab file (e.g., `nm.keytab`) should be present on the NodeManager host and secured with appropriate file permissions (readable only by the YARN user).
* **Valid Kerberos ticket:** You need a valid Kerberos ticket for a user principal that is authorized to submit jobs to the cluster. You can obtain a ticket using the `kinit` command:
  ```bash
  kinit -kt <user>.keytab <user_principal>
  ```
* **YARN and HDFS services are running:** Ensure that the ResourceManager, NodeManager(s), and HDFS services (NameNode, DataNode) are all running.

## 2. Verifying NodeManager Keytab and Principal

The first step is to ensure the NodeManager's Kerberos configuration is correct.

**2.1. Check `yarn-site.xml`**

Verify the following properties are correctly set in the `yarn-site.xml` on the NodeManager host:

```xml
<property>
  <name>yarn.nodemanager.principal</name>
  <value>nm/_HOST@YOUR-REALM.COM</value>
</property>

<property>
  <name>yarn.nodemanager.keytab</name>
  <value>/etc/security/keytabs/nm.keytab</value>
</property>
```

* The `_HOST` placeholder in the principal will be replaced by the NodeManager's actual hostname.
* Ensure the path to the keytab file is correct.

**2.2. Test the Keytab File**

You can use the `klist` and `kinit` commands to verify that the keytab file is valid and contains the correct principal.

```bash
# Check the principals in the keytab
klist -kt /etc/security/keytabs/nm.keytab

# Try to obtain a ticket using the keytab
kinit -kt /etc/security/keytabs/nm.keytab nm/$(hostname -f)@YOUR-REALM.COM

# Check if the ticket was obtained
klist
```

If `kinit` fails, it indicates a problem with the keytab file or the principal in the KDC.

## 3. Checking NodeManager Logs

The NodeManager logs are the most valuable resource for debugging Kerberos-related issues.

* **Log location:** The logs are typically located in `/var/log/hadoop-yarn/yarn` on the NodeManager host.
* **Log file:** The main log file is usually named `yarn-yarn-nodemanager-<hostname>.log`.

**What to look for:**

* **Successful authentication:** On startup, you should see messages indicating a successful Kerberos login:
  ```
  INFO  security.UserGroupInformation: Login successful for user nm/fully.qualified.domain.name@YOUR-REALM.COM using keytab file /etc/security/keytabs/nm.keytab
  ```
* **Kerberos errors:** Search for "Kerberos," "GSS," or "JAAS" in the logs to find potential errors. Common errors include:
    * `javax.security.auth.login.LoginException: Receive timed out` (indicates a problem reaching the KDC)
    * `GSSException: Defective token detected` (often caused by a keytab mismatch)
    * `Client not found in Kerberos database` (the principal does not exist in the KDC)

## 4. Using Hadoop CLI for Testing

The `yarn` command-line interface (CLI) can be used to interact with the cluster and verify that the NodeManager is functioning correctly.

**4.1. Get a User Ticket**

First, make sure you have a valid Kerberos ticket for a regular user (not the `nm` principal).

```bash
kinit <your_username>
```

**4.2. Run `yarn node -list`**

This command will list all the registered NodeManagers. If your NodeManager is listed, it means it has successfully registered with the ResourceManager.

```bash
yarn node -list
```

## 5. Running a Sample YARN Job

The most definitive test is to run a YARN application. This will confirm that the entire workflow—from job submission to container launch—is working with Kerberos.

**5.1. Submit a Sample Job**

The Hadoop distribution includes example applications that are perfect for this purpose. The `pi` example is a good choice.

```bash
yarn jar /usr/hdp/current/hadoop-mapreduce-client/hadoop-mapreduce-examples.jar pi 1 1
```

**5.2. Monitor the Job**

* **Check the ResourceManager UI:** The job should appear in the ResourceManager web UI.
* **Check NodeManager logs:** Monitor the NodeManager logs for messages related to container launches. You should see messages indicating that the container is being launched with the correct user credentials.
* **Check job output:** If the job completes successfully, it confirms that the NodeManager was able to authenticate and run the container.

## 6. Common Troubleshooting Scenarios

* **Clock Skew:** Kerberos is very sensitive to time differences between hosts. Ensure that the time is synchronized across all nodes in the cluster, including the KDC. Use an NTP service to maintain time synchronization.
* **Incorrect Permissions:**
    * The `nm.keytab` file should be owned by the `yarn` user and have `400` or `600` permissions.
    * The directories containing the keytab should also have appropriate permissions.
* **Firewall Issues:** Ensure that there are no firewalls blocking communication between the NodeManager, ResourceManager, and the KDC (typically on port 88).
* **Reverse DNS:** Kerberos relies on reverse DNS lookups. Make sure that the IP address of the NodeManager host resolves to its fully qualified domain name (FQDN). You can use the `host` command to check this:
  ```bash
  host <NodeManager_IP_address>
  ```

By following these steps, you can systematically test and troubleshoot Kerberos authentication for your Hadoop YARN NodeManager.
