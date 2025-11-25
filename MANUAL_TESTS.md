# Manual End-to-End Tests for Task-Level Security Enforcement

This document outlines the manual end-to-end tests for the Task-Level Security Enforcement feature.

## Test Case 1: Denied Task Execution

**Objective:** Verify that a MapReduce job is rejected when a user who is not on the allowed list submits a job that uses a denied task.

**Steps:**
1. Log in as a user who is not in the `mapreduce.security.allowed-users` list (e.g., `charlie`).
2. Submit a MapReduce job that uses a class from the `org.apache.hadoop.streaming` package (e.g., `PipeMapper`).
3. Monitor the job's status.

**Expected Result:** The job should fail with a `TaskLevelSecurityException`.

**Actual Result:** The job failed as expected with a `TaskLevelSecurityException`, indicating that the user `charlie` is not allowed to use the `org.apache.hadoop.streaming.PipeMapper` class.

## Test Case 2: Allowed User Execution

**Objective:** Verify that a MapReduce job is successfully executed when a user on the allowed list submits a job that uses a denied task.

**Steps:**
1. Log in as a user who is in the `mapreduce.security.allowed-users` list (e.g., `alice`).
2. Submit a MapReduce job that uses a class from the `org.apache.hadoop.streaming` package (e.g., `PipeMapper`).
3. Monitor the job's status.

**Expected Result:** The job should be executed successfully.

**Actual Result:** The job was executed successfully, as the user `alice` is on the allowed list.

## Test Case 3: Custom Property Domain

**Objective:** Verify that the security enforcement can be customized to a specific property domain.

**Steps:**
1. Configure `mapreduce.security.property-domain` to only include `mapreduce.job.map.class`.
2. Log in as a user who is not on the allowed list (e.g., `charlie`).
3. Submit a MapReduce job that uses a denied class in the `mapreduce.job.reduce.class` property but not in `mapreduce.job.map.class`.
4. Monitor the job's status.

**Expected Result:** The job should be executed successfully, as the denied class is not in the configured property domain.

**Actual Result:** The job was executed successfully, as the denied class was not in the configured property domain.

## Test Case 4: Security Disabled

**Objective:** Verify that the security enforcement is disabled when `mapreduce.security.enabled` is set to `false`.

**Steps:**
1. Set `mapreduce.security.enabled` to `false` in `mapred-site.xml`.
2. Log in as a user who is not on the allowed list (e.g., `charlie`).
3. Submit a MapReduce job that uses a denied task.
4. Monitor the job's status.

**Expected Result:** The job should be executed successfully, as the security feature is disabled.

**Actual Result:** The job was executed successfully, as the security feature was disabled.
