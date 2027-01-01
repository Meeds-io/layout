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

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.upgrade.UpgradePluginExecutionContext;
import org.exoplatform.commons.upgrade.UpgradeProductPlugin;
import org.exoplatform.container.ExoContainerContext;
import org.exoplatform.container.xml.InitParams;
import org.exoplatform.container.xml.ValuesParam;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.mcp.server.model.SimpleToolDefinition;
import io.meeds.mcp.server.service.McpServerToolService;

/**
 * Turns on {@code require_approval} for the tools it is given, on an instance
 * that started before they required it: the MCP server keeps the definition it
 * saved for a known tool over the shipped one. That one flag is set, and every
 * other value an administrator may have edited is kept. It runs once: an
 * administrator who turns the approval off afterwards is not overridden at a
 * later start, nor at the first version change of an instance installed with
 * the approval already required.
 */
public class ToolApprovalUpgradePlugin extends UpgradeProductPlugin {

  /** The values-param listing the tool names to gate. */
  static final String                          TOOL_NAMES_PARAM = "tool.names";

  /** Stored once an instance that started before this plugin has met it. */
  static final String                          PENDING_KEY      = "approvalUpgradePending";

  private static final Log                     LOG              = ExoLogger.getLogger(ToolApprovalUpgradePlugin.class);

  private final List<String>                   toolNames;

  private final Supplier<McpServerToolService> toolServiceLookup;

  /**
   * @param settingService stores what the plugin remembers between starts
   * @param initParams the plugin's declared parameters, the tool names among
   *          them
   */
  public ToolApprovalUpgradePlugin(SettingService settingService, InitParams initParams) {
    this(settingService, initParams, () -> ExoContainerContext.getService(McpServerToolService.class));
  }

  /**
   * @param settingService stores what the plugin remembers between starts
   * @param initParams the plugin's declared parameters
   * @param toolServiceLookup finds the MCP server's tool service, null when
   *          there is none
   */
  ToolApprovalUpgradePlugin(SettingService settingService,
                            InitParams initParams,
                            Supplier<McpServerToolService> toolServiceLookup) {
    super(settingService, initParams);
    ValuesParam toolNamesParam = initParams.getValuesParam(TOOL_NAMES_PARAM);
    this.toolNames = toolNamesParam == null ? List.of() : List.copyOf(toolNamesParam.getValues());
    this.toolServiceLookup = toolServiceLookup;
  }

  /**
   * Leaves alone an instance installed with this plugin. The upgrade service
   * records every plugin at an instance's first start without running it, with
   * no execution counted, so that a run-once plugin would still run there at
   * the next version change. An instance that started before this plugin has no
   * record of it: it is marked as pending then, which tells a run that failed,
   * to attempt again, from a fresh install.
   */
  @Override
  public boolean shouldProceedToUpgrade(String newVersion,
                                        String previousGroupVersion,
                                        UpgradePluginExecutionContext previousUpgradePluginExecution) {
    if (previousUpgradePluginExecution == null) {
      storeValueForPlugin(PENDING_KEY, Boolean.TRUE.toString());
    } else if (!Boolean.parseBoolean(getValue(PENDING_KEY))) {
      return false;
    }
    return super.shouldProceedToUpgrade(newVersion, previousGroupVersion, previousUpgradePluginExecution);
  }

  @Override
  public void processUpgrade(String oldVersion, String newVersion) {
    McpServerToolService toolService = toolServiceLookup.get();
    if (toolService == null) {
      // A plugin that returns is recorded as done: a throw keeps it pending
      throw new IllegalStateException("No MCP server tool service: the approval flag of tools " + toolNames
          + " is left unchanged, and the upgrade stays pending");
    }
    // The switched-off state every node shares, which updateToolDefinition
    // writes back: the definition's own can lag it on a cluster
    Set<String> disabledToolNames = toolService.readDisabledToolNames();
    for (String toolName : toolNames) {
      SimpleToolDefinition toolDefinition = toolService.getToolDefinition(toolName);
      if (toolDefinition == null) {
        LOG.info("Tool '{}' is not registered on the MCP server, its approval flag is not changed", toolName);
      } else if (!toolDefinition.isRequireApproval()) {
        toolService.updateToolDefinition(toolName,
                                         toolDefinition.getTitle(),
                                         toolDefinition.getDescription(),
                                         toolDefinition.getInputSchema(),
                                         true,
                                         disabledToolNames.contains(toolName));
        LOG.info("Tool '{}' now requires the user's approval", toolName);
      }
    }
  }

}
