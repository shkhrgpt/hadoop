#!/usr/bin/env bash

# Licensed to the Apache Software Foundation (ASF) under one or more
# contributor license agreements.  See the NOTICE file distributed with
# this work for additional information regarding copyright ownership.
# The ASF licenses this file to You under the Apache License, Version 2.0
# (the "License"); you may not use this file except in compliance with
# the License.  You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

set -e

# This script tests the start-build-env.sh script.

# --- Mocks ---

# Create a temporary directory for our mock commands
MOCK_DIR=$(mktemp -d)
export PATH=${MOCK_DIR}:${PATH}

# Mock for `docker`
cat > "${MOCK_DIR}/docker" <<'EOF'
#!/usr/bin/env bash
echo "docker $@" >> "${DOCKER_CALLS_LOG}"
EOF
chmod +x "${MOCK_DIR}/docker"

# Mock for `id`
cat > "${MOCK_DIR}/id" <<'EOF'
#!/usr/bin/env bash
if [ "$1" == "-u" ]; then
  echo "1000"
elif [ "$1" == "-g" ]; then
  echo "1000"
fi
EOF
chmod +x "${MOCK_DIR}/id"

# Mock for `uname`
cat > "${MOCK_DIR}/uname" <<'EOF'
#!/usr/bin/env bash
if [ "$1" == "-s" ]; then
  echo "Linux"
fi
EOF
chmod +x "${MOCK_DIR}/uname"

# Mock for `selinuxenabled`
cat > "${MOCK_DIR}/selinuxenabled" <<'EOF'
#!/usr/bin/env bash
exit 1 # selinux is disabled
EOF
chmod +x "${MOCK_DIR}/selinuxenabled"


# --- Test Cases ---

function setup() {
  # Create a temporary file to log docker calls
  DOCKER_CALLS_LOG=$(mktemp)
  export DOCKER_CALLS_LOG
}

function teardown() {
  # Clean up the log file and mock directory
  rm -f "${DOCKER_CALLS_LOG}"
}

function run_test() {
  local test_name="$1"
  local expected_dockerfile="$2"
  local os_platform_suffix="$3"
  shift 3
  local start_build_env_args=("$@")

  echo "--- Running test: ${test_name} ---"

  cd "$(dirname "$0")/.."

  ./start-build-env.sh "${start_build_env_args[@]}"

  local expected_build_command="docker build -t hadoop-build -f ${expected_dockerfile} dev-support/docker"
  if ! head -n 1 "${DOCKER_CALLS_LOG}" | grep -qF "${expected_build_command}"; then
    echo "FAILED: ${test_name}"
    echo "  Expected first docker command to contain: ${expected_build_command}"
    echo "  Actual docker calls:"
    cat "${DOCKER_CALLS_LOG}"
    return 1
  fi

  local user_specific_docker_build="docker build -t hadoop-build${os_platform_suffix}-1000 -"
  if ! sed -n '2p' "${DOCKER_CALLS_LOG}" | grep -qF "${user_specific_docker_build}"; then
      echo "FAILED: ${test_name}"
      echo "  Expected second docker command to contain: ${user_specific_docker_build}"
      echo "  Actual docker calls:"
      cat "${DOCKER_CALLS_LOG}"
      return 1
  fi

  echo "PASSED: ${test_name}"
  return 0
}

# --- Main ---

function main() {
  local failed_tests=0

  setup
  run_test "Default OS" "dev-support/docker/Dockerfile" "" || ((failed_tests++))
  teardown && setup

  run_test "Ubuntu 20" "dev-support/docker/Dockerfile" "" "ubuntu_20" || ((failed_tests++))
  teardown && setup

  run_test "Debian 11" "dev-support/docker/Dockerfile_debian_11" "_debian_11" "debian_11" || ((failed_tests++))
  teardown && setup

  echo "--- Running test: Non-existent platform ---"
  cd "$(dirname "$0")/.."
  if ./start-build-env.sh "non_existent_platform"; then
      echo "FAILED: Non-existent platform test should have failed but it passed."
      ((failed_tests++))
  else
      echo "PASSED: Non-existent platform"
  fi
  teardown

  # Cleanup mock directory
  rm -rf "${MOCK_DIR}"

  if [ "${failed_tests}" -gt 0 ]; then
    echo "${failed_tests} test(s) failed."
    exit 1
  else
    echo "All tests passed!"
  fi
}

main
