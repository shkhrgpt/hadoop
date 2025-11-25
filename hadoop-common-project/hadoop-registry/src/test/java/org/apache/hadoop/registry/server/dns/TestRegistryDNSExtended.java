/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.hadoop.registry.server.dns;

import org.apache.hadoop.conf.Configuration;
import org.apache.hadoop.registry.client.api.RegistryConstants;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xbill.DNS.DClass;
import org.xbill.DNS.Message;
import org.xbill.DNS.Name;
import org.xbill.DNS.Rcode;
import org.xbill.DNS.Record;
import org.xbill.DNS.Section;
import org.xbill.DNS.Type;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class TestRegistryDNSExtended extends Assertions {

  private MockRegistryDNS registryDNS;

  @BeforeEach
  public void initialize() throws Exception {
    registryDNS = new MockRegistryDNS("TestRegistry");
    Configuration conf = new Configuration();
    conf.set(RegistryConstants.KEY_DNS_DOMAIN, "dev.test");
    conf.set(RegistryConstants.KEY_DNS_ZONE_SUBNET, "172.17.0");
    conf.setTimeDuration(RegistryConstants.KEY_DNS_TTL, 30L, TimeUnit.SECONDS);

    registryDNS.setDomainName(conf);
    registryDNS.initializeZones(conf);
  }

  @Test
  public void testCNAMEChaining() throws Exception {
    // Setup mock behavior
    Name aliasName = Name.fromString("alias.example.com.");
    Name targetName = Name.fromString("target.example.com.");

    // 1. Query for alias.example.com -> returns CNAME to target.example.com
    // Use the RemoteAnswer structure to return aliases
    registryDNS.addRemoteAnswer(aliasName, Type.A,
        new RegistryDNS.RemoteAnswer(null, new Name[]{targetName}, Rcode.NOERROR));

    // 2. Query for target.example.com (triggered by chain) -> returns A record
    Record[] answers = new Record[] {
        new org.xbill.DNS.ARecord(targetName, DClass.IN, 60, InetAddress.getByName("1.2.3.4"))
    };
    registryDNS.addRemoteAnswer(targetName, Type.CNAME,
        new RegistryDNS.RemoteAnswer(answers, null, Rcode.NOERROR));
    // Note: The code checks CNAME then DNAME for the target.

    // Perform the query
    Message query = Message.newQuery(Record.newRecord(aliasName, Type.A, DClass.IN));
    byte[] responseBytes = registryDNS.generateReply(query, null);
    Message response = new Message(responseBytes);

    assertEquals(Rcode.NOERROR, response.getRcode());
    // Should have the A record in the answer
    Record[] responseAnswers = response.getSectionArray(Section.ANSWER);
    assertTrue(responseAnswers.length > 0, "Should have answers");
    assertEquals(Type.A, responseAnswers[0].getType());
    assertEquals("1.2.3.4", ((org.xbill.DNS.ARecord)responseAnswers[0]).getAddress().getHostAddress());
  }

  @Test
  public void testDNAMEChaining() throws Exception {
      // Setup mock behavior
      Name aliasName = Name.fromString("alias.example.com.");
      Name targetName = Name.fromString("target.example.com.");

      // 1. Query for alias -> returns aliases
      registryDNS.addRemoteAnswer(aliasName, Type.A,
          new RegistryDNS.RemoteAnswer(null, new Name[]{targetName}, Rcode.NOERROR));

      // 2. Query for target -> CNAME returns null/empty
      registryDNS.addRemoteAnswer(targetName, Type.CNAME,
          new RegistryDNS.RemoteAnswer(null, null, Rcode.NOERROR));

      // 3. Query for target -> DNAME returns answer
      Record[] answers = new Record[] {
          new org.xbill.DNS.ARecord(targetName, DClass.IN, 60, InetAddress.getByName("5.6.7.8"))
      };
      registryDNS.addRemoteAnswer(targetName, Type.DNAME,
          new RegistryDNS.RemoteAnswer(answers, null, Rcode.NOERROR));

      // Perform the query
      Message query = Message.newQuery(Record.newRecord(aliasName, Type.A, DClass.IN));
      byte[] responseBytes = registryDNS.generateReply(query, null);
      Message response = new Message(responseBytes);

      assertEquals(Rcode.NOERROR, response.getRcode());
      Record[] responseAnswers = response.getSectionArray(Section.ANSWER);
      assertTrue(responseAnswers.length > 0, "Should have answers");
      assertEquals(Type.A, responseAnswers[0].getType());
      assertEquals("5.6.7.8", ((org.xbill.DNS.ARecord)responseAnswers[0]).getAddress().getHostAddress());
  }

  @Test
  public void testNXDOMAIN() throws Exception {
    Name name = Name.fromString("missing.example.com.");
    registryDNS.addRemoteAnswer(name, Type.A,
        new RegistryDNS.RemoteAnswer(null, null, Rcode.NXDOMAIN));

    Message query = Message.newQuery(Record.newRecord(name, Type.A, DClass.IN));
    byte[] responseBytes = registryDNS.generateReply(query, null);
    Message response = new Message(responseBytes);

    assertEquals(Rcode.NXDOMAIN, response.getRcode());
  }

  // Mock class to override getRecords
  public static class MockRegistryDNS extends RegistryDNS {

    private Map<String, RemoteAnswer> mockAnswers = new HashMap<>();

    public MockRegistryDNS(String name) {
      super(name);
    }

    public void addRemoteAnswer(Name name, int type, RemoteAnswer answer) {
      mockAnswers.put(key(name, type), answer);
    }

    private String key(Name name, int type) {
      return name.toString() + "/" + type;
    }

    @Override
    protected RemoteAnswer getRecords(Name name, int type) {
      if (mockAnswers.containsKey(key(name, type))) {
        return mockAnswers.get(key(name, type));
      }
      // Default to NXDOMAIN if not mocked
      return new RemoteAnswer(null, null, Rcode.NXDOMAIN);
    }
  }
}
