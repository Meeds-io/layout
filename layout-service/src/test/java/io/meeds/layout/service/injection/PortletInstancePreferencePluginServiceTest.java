/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 */
package io.meeds.layout.service.injection;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import io.meeds.layout.plugin.PortletInstancePreferencePlugin;
import io.meeds.layout.service.PortletInstanceService;

import jakarta.annotation.PostConstruct;

@ExtendWith(MockitoExtension.class)
class PortletInstancePreferencePluginServiceTest {

  @Mock
  private PortletInstanceService                                         portletInstanceService;

  @Mock
  private ApplicationContext                                             applicationContext;

  @Mock
  private PortletInstancePreferencePlugin                                plugin;

  @Captor
  private ArgumentCaptor<Supplier<Map<String, PortletInstancePreferencePlugin>>> collectedPlugins;

  /**
   * The start names the collected plugins to the service without listing or
   * asking any: a plugin another add-on's context contributes is created by
   * its first call, and one that cannot be created must not fail the start.
   */
  @Test
  void theStartAsksNoCollectedPluginAnything() {
    PortletInstancePreferencePluginService pluginService = new PortletInstancePreferencePluginService();
    ReflectionTestUtils.setField(pluginService, "portletInstanceService", portletInstanceService);
    pluginService.setApplicationContext(applicationContext);

    pluginService.init();

    verify(portletInstanceService).setCollectedPreferencePlugins(collectedPlugins.capture());
    verify(portletInstanceService, never()).addPortletInstancePreferencePlugin(any());
    verifyNoInteractions(applicationContext, plugin);

    when(applicationContext.getBeansOfType(PortletInstancePreferencePlugin.class)).thenReturn(Map.of("pluginBean", plugin));
    assertSame(plugin, collectedPlugins.getValue().get().get("pluginBean"));
    verifyNoInteractions(plugin);
  }

  /**
   * The start hook is the framework's call: a test calling it by hand does not
   * see its annotation removed.
   */
  @Test
  void theStartHookIsCalledByTheFramework() throws NoSuchMethodException {
    assertTrue(PortletInstancePreferencePluginService.class.getMethod("init").isAnnotationPresent(PostConstruct.class));
  }

}
