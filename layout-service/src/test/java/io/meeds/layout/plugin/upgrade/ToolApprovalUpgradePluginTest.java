/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2027 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */

package io.meeds.layout.plugin.upgrade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.api.settings.SettingValue;
import org.exoplatform.commons.upgrade.UpgradePluginExecutionContext;
import org.exoplatform.commons.upgrade.UpgradeProductPlugin;
import org.exoplatform.container.xml.InitParams;
import org.exoplatform.container.xml.ValueParam;
import org.exoplatform.container.xml.ValuesParam;

import io.meeds.mcp.server.model.SimpleToolDefinition;
import io.meeds.mcp.server.service.McpServerToolService;

@ExtendWith(MockitoExtension.class)
class ToolApprovalUpgradePluginTest {

  private static final String             OLD_VERSION = "7.2.0";

  private static final String             NEW_VERSION = "7.3.0";

  private final Map<String, SettingValue<?>> settings    = new HashMap<>();

  @Mock
  private SettingService                  settingService;

  @Mock
  private McpServerToolService            toolService;

  @BeforeEach
  @SuppressWarnings("rawtypes")
  void setUp() {
    lenient().doAnswer(invocation -> settings.put(invocation.getArgument(2), invocation.getArgument(3)))
             .when(settingService)
             .set(any(), any(), anyString(), any());
    lenient().doAnswer(invocation -> settings.get(invocation.<String> getArgument(2)))
             .when(settingService)
             .get(any(), any(), anyString());
  }

  @Test
  void anInstanceThatStartedBeforeThePluginRunsItOnceOnly() {
    ToolApprovalUpgradePlugin plugin = plugin(toolService, "create_site");

    assertTrue(plugin.shouldProceedToUpgrade(NEW_VERSION, OLD_VERSION, null));
    // a run that failed is recorded with no execution: it is attempted again
    assertTrue(plugin.shouldProceedToUpgrade(NEW_VERSION, OLD_VERSION, new UpgradePluginExecutionContext(OLD_VERSION, 0)));
    // once done, an administrator's later choice stays, whatever the version
    assertFalse(plugin.shouldProceedToUpgrade(NEW_VERSION, NEW_VERSION, new UpgradePluginExecutionContext(NEW_VERSION, 1)));
    assertFalse(plugin.shouldProceedToUpgrade("7.4.0", NEW_VERSION, new UpgradePluginExecutionContext(NEW_VERSION, 1)));
  }

  @Test
  void anInstanceInstalledWithThePluginNeverRunsIt() {
    UpgradePluginExecutionContext recordedAtFirstStart = new UpgradePluginExecutionContext(NEW_VERSION, 0);

    assertFalse(plugin(toolService, "create_site").shouldProceedToUpgrade("7.4.0", NEW_VERSION, recordedAtFirstStart));
  }

  @Test
  void raisesTheFlagAloneAndKeepsASwitchedOffToolOff() {
    when(toolService.getToolDefinition("create_site")).thenReturn(definition("create_site", false));
    when(toolService.readDisabledToolNames()).thenReturn(Set.of("create_site"));

    plugin(toolService, "create_site").processUpgrade(OLD_VERSION, NEW_VERSION);

    verify(toolService).updateToolDefinition("create_site",
                                             "Admin title",
                                             "Admin description",
                                             "{\"type\":\"object\"}",
                                             true,
                                             true);
  }

  @Test
  void skipsAnUnknownToolAndOneThatAlreadyAsks() {
    when(toolService.getToolDefinition("unknown")).thenReturn(null);
    when(toolService.getToolDefinition("update_site")).thenReturn(definition("update_site", true));
    when(toolService.getToolDefinition("create_page")).thenReturn(definition("create_page", false));

    plugin(toolService, "unknown", "update_site", "create_page").processUpgrade(OLD_VERSION, NEW_VERSION);

    verify(toolService, never()).updateToolDefinition(eq("unknown"), any(), any(), any(), anyBoolean(), anyBoolean());
    verify(toolService, never()).updateToolDefinition(eq("update_site"), any(), any(), any(), anyBoolean(), anyBoolean());
    verify(toolService).updateToolDefinition(eq("create_page"), any(), any(), any(), eq(true), eq(false));
  }

  @Test
  void staysPendingWithoutTheToolServiceOrTheSwitchedOffStates() {
    ToolApprovalUpgradePlugin withoutService = plugin(null, "create_site");
    assertThrows(IllegalStateException.class, () -> withoutService.processUpgrade(OLD_VERSION, NEW_VERSION));

    when(toolService.readDisabledToolNames()).thenThrow(new IllegalStateException("unreadable"));
    ToolApprovalUpgradePlugin withoutStates = plugin(toolService, "create_site");
    assertThrows(IllegalStateException.class, () -> withoutStates.processUpgrade(OLD_VERSION, NEW_VERSION));
    verify(toolService, never()).updateToolDefinition(anyString(), any(), any(), any(), anyBoolean(), anyBoolean());
  }

  @Test
  void theDeclarationNamesTheFourToolsAndRunsOnce() throws Exception {
    String configuration = Files.readString(Path.of("../layout-webapp/src/main/webapp/WEB-INF/conf/configuration.xml"));
    String declaration = configuration.substring(configuration.indexOf("<component-plugin profiles=\"mcp-server\">"));

    assertTrue(declaration.contains("<type>" + ToolApprovalUpgradePlugin.class.getName() + "</type>"));
    assertTrue(declaration.replaceAll("\\s", "")
                          .contains("<name>" + UpgradeProductPlugin.UPGRADE_PLUGIN_EXECUTE_ONCE_PARAMETER
                              + "</name><value>true</value>"));
    assertEquals(List.of("create_site", "update_site", "create_page", "update_page"),
                 declaration.substring(declaration.indexOf("<name>" + ToolApprovalUpgradePlugin.TOOL_NAMES_PARAM))
                            .lines()
                            .filter(line -> line.contains("<value>"))
                            .map(line -> line.replaceAll("</?value>", "").trim())
                            .toList());
  }

  private SimpleToolDefinition definition(String name, boolean requireApproval) {
    SimpleToolDefinition definition = new SimpleToolDefinition();
    definition.setName(name);
    definition.setTitle("Admin title");
    definition.setDescription("Admin description");
    definition.setInputSchema("{\"type\":\"object\"}");
    definition.setRequireApproval(requireApproval);
    return definition;
  }

  private ToolApprovalUpgradePlugin plugin(McpServerToolService service, String... toolNames) {
    InitParams initParams = new InitParams();
    initParams.addParameter(valueParam(UpgradeProductPlugin.PRODUCT_GROUP_ID, "org.exoplatform.social"));
    initParams.addParameter(valueParam(UpgradeProductPlugin.UPGRADE_PLUGIN_EXECUTE_ONCE_PARAMETER, "true"));
    ValuesParam names = new ValuesParam();
    names.setName(ToolApprovalUpgradePlugin.TOOL_NAMES_PARAM);
    names.setValues(new ArrayList<>(List.of(toolNames)));
    initParams.addParameter(names);
    ToolApprovalUpgradePlugin plugin = new ToolApprovalUpgradePlugin(settingService, initParams, () -> service);
    plugin.setName("LayoutToolApprovalUpgradePlugin");
    return plugin;
  }

  private ValueParam valueParam(String name, String value) {
    ValueParam param = new ValueParam();
    param.setName(name);
    param.setValue(value);
    return param;
  }

}
