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
package io.meeds.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.exoplatform.container.configuration.ConfigurationUnmarshaller;
import org.exoplatform.container.xml.ComponentPlugin;
import org.exoplatform.container.xml.Configuration;

/**
 * Reads the webapp's configuration files with the server's own reader, which
 * refuses a whole file when its elements are not in the expected order.
 */
class LayoutConfigurationFilesTest {

  private static final Path   WEBAPP          = Path.of("src/main/webapp");

  private static final String UPGRADE_SERVICE = "org.exoplatform.commons.upgrade.UpgradeProductService";

  @ParameterizedTest
  @ValueSource(strings = { "META-INF/exo-conf/configuration.xml", "WEB-INF/conf/configuration.xml",
      "WEB-INF/conf/layout/dynamic-container-configuration.xml" })
  void theServerReadsTheFile(String file) throws Exception {
    assertNotNull(read(file));
  }

  @Test
  void theApprovalUpgradeAndTheImport_areBothRead() throws Exception {
    Configuration configuration = read("WEB-INF/conf/configuration.xml");

    assertEquals(List.of("war:/conf/layout/dynamic-container-configuration.xml"), configuration.getImports());
    List<ComponentPlugin> plugins = configuration.getExternalComponentPlugins(UPGRADE_SERVICE).getComponentPlugins();
    assertEquals(1, plugins.size());
    assertEquals("io.meeds.layout.plugin.upgrade.ToolApprovalUpgradePlugin", plugins.get(0).getType());
    assertEquals(List.of("create_site", "update_site", "create_page", "update_page"),
                 plugins.get(0).getInitParams().getValuesParam("tool.names").getValues());
  }

  private static Configuration read(String file) throws Exception {
    return new ConfigurationUnmarshaller(Set.of("mcp-server")).unmarshall(WEBAPP.resolve(file).toUri().toURL());
  }

}
