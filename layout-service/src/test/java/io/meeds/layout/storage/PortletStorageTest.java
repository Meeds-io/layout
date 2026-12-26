/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2024 Meeds Association contact@meeds.io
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
package io.meeds.layout.storage;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.gatein.common.i18n.LocalizedString;
import org.gatein.pc.api.Portlet;
import org.gatein.pc.api.PortletInvoker;
import org.gatein.pc.api.info.CapabilitiesInfo;
import org.gatein.pc.api.info.MetaInfo;
import org.gatein.pc.api.info.ModeInfo;
import org.gatein.pc.api.info.PortletInfo;
import org.gatein.pc.api.info.PreferencesInfo;
import org.gatein.pc.portlet.impl.info.ContainerCapabilitiesInfo;
import org.gatein.pc.portlet.impl.info.ContainerMetaInfo;
import org.gatein.pc.portlet.impl.info.ContainerPortletInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import io.meeds.layout.model.PortletDescriptor;

import lombok.SneakyThrows;

@SpringBootTest(classes = { PortletStorage.class, })
@ExtendWith(MockitoExtension.class)
public class PortletStorageTest {

  private static final String MODE             = "edit";

  private static final String VIEW_MODE        = "view";

  private static final String NAME             = "name";

  private static final String APPLICATION_NAME = "test";

  private static final String PORTLET_NAME     = "portlet";

  @MockitoBean
  private PortletInvoker      portletInvoker;

  @Mock
  private PortletInfo         portletInfo;

  @Mock
  private MetaInfo            metaInfo;

  @Mock
  private Portlet             portlet;

  @Mock
  private CapabilitiesInfo    capabilitiesInfo;

  @Mock
  private ModeInfo            modeInfo;

  @Mock
  private PreferencesInfo     preferencesInfo;

  @Mock
  private LocalizedString     nameLS;

  @Mock
  private LocalizedString     descriptionLS;

  @Autowired
  private PortletStorage      portletStorage;

  @BeforeEach
  public void init() {
    portletStorage.setPortletDescriptors(null);
  }

  @Test
  @SneakyThrows
  public void getPortletDescriptors() {
    when(portletInvoker.getPortlets()).thenReturn(Collections.singleton(portlet));
    when(portlet.getInfo()).thenReturn(portletInfo);
    when(portletInfo.getApplicationName()).thenReturn(APPLICATION_NAME);
    when(portletInfo.getName()).thenReturn(PORTLET_NAME);
    when(portletInfo.getMeta()).thenReturn(metaInfo);
    when(portletInfo.getCapabilities()).thenReturn(capabilitiesInfo);
    when(capabilitiesInfo.getModes(org.gatein.common.net.media.MediaType.create("text/html"))).thenReturn(Collections.singleton(modeInfo));
    when(modeInfo.getModeName()).thenReturn(MODE);
    when(metaInfo.getMetaValue(MetaInfo.DISPLAY_NAME)).thenReturn(nameLS);
    when(metaInfo.getMetaValue(MetaInfo.DESCRIPTION)).thenReturn(descriptionLS);
    when(nameLS.getDefaultString()).thenReturn(NAME);

    List<PortletDescriptor> portletDescriptors = portletStorage.getPortletDescriptors();
    assertNotNull(portletDescriptors);
    assertEquals(1, portletDescriptors.size());

    PortletDescriptor portletDescriptor = portletDescriptors.get(0);
    assertEquals(APPLICATION_NAME, portletDescriptor.getApplicationName());
    assertEquals(PORTLET_NAME, portletDescriptor.getPortletName());
    assertEquals(APPLICATION_NAME + "/" + PORTLET_NAME, portletDescriptor.getContentId());
    assertEquals(PORTLET_NAME, portletDescriptor.getDescription());
    assertEquals(NAME, portletDescriptor.getName());
    assertEquals(Collections.singletonList(MODE), portletDescriptor.getSupportedModes());
    assertEquals(Collections.singletonList(MODE), portletDescriptor.getInstanceSupportedModes());
  }

  @Test
  public void instanceEditModeIsWithheldWhenThePortletDeclaresItsParameterFalse() {
    PortletDescriptor portletDescriptor = describeContainerPortlet("false");

    // the page editor reads the supported modes: it keeps the EDIT mode
    assertEquals(List.of(VIEW_MODE, MODE), portletDescriptor.getSupportedModes());
    // the Portlets administration and the site layout editor read the instance modes: they lose it
    assertEquals(List.of(VIEW_MODE), portletDescriptor.getInstanceSupportedModes());
  }

  @Test
  public void instanceEditModeIsKeptWhenThePortletDeclaresNoParameter() {
    PortletDescriptor portletDescriptor = describeContainerPortlet(null);

    assertEquals(List.of(VIEW_MODE, MODE), portletDescriptor.getSupportedModes());
    assertEquals(List.of(VIEW_MODE, MODE), portletDescriptor.getInstanceSupportedModes());
  }

  @Test
  public void instanceEditModeIsKeptWhenThePortletDeclaresItsParameterTrue() {
    PortletDescriptor portletDescriptor = describeContainerPortlet("true");

    assertEquals(List.of(VIEW_MODE, MODE), portletDescriptor.getSupportedModes());
    assertEquals(List.of(VIEW_MODE, MODE), portletDescriptor.getInstanceSupportedModes());
  }

  @Test
  @SneakyThrows
  public void getPortletDescriptor() {
    when(portletInvoker.getPortlets()).thenReturn(Collections.singleton(portlet));
    when(portlet.getInfo()).thenReturn(portletInfo);
    when(portletInfo.getApplicationName()).thenReturn(APPLICATION_NAME);
    when(portletInfo.getName()).thenReturn(PORTLET_NAME);
    when(portletInfo.getMeta()).thenReturn(metaInfo);
    when(portletInfo.getCapabilities()).thenReturn(capabilitiesInfo);
    when(capabilitiesInfo.getModes(org.gatein.common.net.media.MediaType.create("text/html"))).thenReturn(Collections.singleton(modeInfo));
    when(modeInfo.getModeName()).thenReturn(MODE);
    when(metaInfo.getMetaValue(MetaInfo.DISPLAY_NAME)).thenReturn(nameLS);
    when(metaInfo.getMetaValue(MetaInfo.DESCRIPTION)).thenReturn(descriptionLS);
    when(nameLS.getDefaultString()).thenReturn(NAME);

    PortletDescriptor portletDescriptor = portletStorage.getPortletDescriptor(PORTLET_NAME);
    assertEquals(APPLICATION_NAME, portletDescriptor.getApplicationName());
    assertEquals(PORTLET_NAME, portletDescriptor.getPortletName());
    assertEquals(APPLICATION_NAME + "/" + PORTLET_NAME, portletDescriptor.getContentId());
    assertEquals(PORTLET_NAME, portletDescriptor.getDescription());
    assertEquals(NAME, portletDescriptor.getName());
    assertEquals(Collections.singletonList(MODE), portletDescriptor.getSupportedModes());
    assertEquals(Collections.singletonList(MODE), portletDescriptor.getInstanceSupportedModes());

    when(portlet.isRemote()).thenReturn(true);
    portletStorage.setPortletDescriptors(null);
    assertNull(portletStorage.getPortletDescriptor(PORTLET_NAME));
  }

  @Test
  @SneakyThrows
  public void getPortletDescriptorReadsTheProtectedPreferences() {
    ContainerPortletInfo containerInfo = mock(ContainerPortletInfo.class);
    when(portletInvoker.getPortlets()).thenReturn(Collections.singleton(portlet));
    when(portlet.getInfo()).thenReturn(containerInfo);
    when(containerInfo.getApplicationName()).thenReturn(APPLICATION_NAME);
    when(containerInfo.getName()).thenReturn(PORTLET_NAME);
    ContainerMetaInfo containerMetaInfo = mock(ContainerMetaInfo.class);
    ContainerCapabilitiesInfo containerCapabilitiesInfo = mock(ContainerCapabilitiesInfo.class);
    when(containerInfo.getMeta()).thenReturn(containerMetaInfo);
    when(containerInfo.getCapabilities()).thenReturn(containerCapabilitiesInfo);
    when(containerInfo.getInitParameter("layout-content-editable")).thenReturn("true");
    when(containerInfo.getInitParameter(PortletStorage.PROTECTED_PREFERENCES_PARAM)).thenReturn(" groupIds, showHidden ,,groupIds ");

    assertEquals(List.of("groupIds", "showHidden"), portletStorage.getPortletDescriptor(PORTLET_NAME).getProtectedPreferences());

    when(containerInfo.getInitParameter(PortletStorage.PROTECTED_PREFERENCES_PARAM)).thenReturn(null);
    portletStorage.setPortletDescriptors(null);
    assertEquals(List.of(), portletStorage.getPortletDescriptor(PORTLET_NAME).getProtectedPreferences());
  }

  @Test
  @SneakyThrows
  public void getPortletDescriptorReadsTheAdministratorPreferences() {
    ContainerPortletInfo containerInfo = mock(ContainerPortletInfo.class);
    when(portletInvoker.getPortlets()).thenReturn(Collections.singleton(portlet));
    when(portlet.getInfo()).thenReturn(containerInfo);
    when(containerInfo.getApplicationName()).thenReturn(APPLICATION_NAME);
    when(containerInfo.getName()).thenReturn(PORTLET_NAME);
    ContainerMetaInfo containerMetaInfo = mock(ContainerMetaInfo.class);
    ContainerCapabilitiesInfo containerCapabilitiesInfo = mock(ContainerCapabilitiesInfo.class);
    when(containerInfo.getMeta()).thenReturn(containerMetaInfo);
    when(containerInfo.getCapabilities()).thenReturn(containerCapabilitiesInfo);
    when(containerInfo.getInitParameter("layout-content-editable")).thenReturn("true");
    when(containerInfo.getInitParameter(PortletStorage.PROTECTED_PREFERENCES_PARAM)).thenReturn(null);
    when(containerInfo.getInitParameter("layout-administrator-preferences")).thenReturn(" data.init, other ,,data.init ");

    assertEquals(List.of("data.init", "other"),
                 portletStorage.getPortletDescriptor(PORTLET_NAME).getAdministratorPreferences());
    assertEquals(List.of(), portletStorage.getPortletDescriptor(PORTLET_NAME).getProtectedPreferences());

    when(containerInfo.getInitParameter("layout-administrator-preferences")).thenReturn(null);
    portletStorage.setPortletDescriptors(null);
    assertEquals(List.of(), portletStorage.getPortletDescriptor(PORTLET_NAME).getAdministratorPreferences());
  }

  @SneakyThrows
  private PortletDescriptor describeContainerPortlet(String instanceEditModeParameter) {
    ContainerPortletInfo containerPortletInfo = mock(ContainerPortletInfo.class);
    ContainerMetaInfo containerMetaInfo = mock(ContainerMetaInfo.class);
    ContainerCapabilitiesInfo containerCapabilitiesInfo = mock(ContainerCapabilitiesInfo.class);
    ModeInfo viewModeInfo = mock(ModeInfo.class);
    ModeInfo editModeInfo = mock(ModeInfo.class);
    Set<ModeInfo> modes = new LinkedHashSet<>(List.of(viewModeInfo, editModeInfo));
    when(viewModeInfo.getModeName()).thenReturn(VIEW_MODE);
    when(editModeInfo.getModeName()).thenReturn(MODE);
    when(portletInvoker.getPortlets()).thenReturn(Collections.singleton(portlet));
    when(portlet.getInfo()).thenReturn(containerPortletInfo);
    when(containerPortletInfo.getApplicationName()).thenReturn(APPLICATION_NAME);
    when(containerPortletInfo.getName()).thenReturn(PORTLET_NAME);
    when(containerPortletInfo.getMeta()).thenReturn(containerMetaInfo);
    when(containerPortletInfo.getCapabilities()).thenReturn(containerCapabilitiesInfo);
    when(containerPortletInfo.getInitParameter("layout-content-editable")).thenReturn(null);
    when(containerPortletInfo.getInitParameter(PortletStorage.PROTECTED_PREFERENCES_PARAM)).thenReturn(null);
    when(containerPortletInfo.getInitParameter(PortletStorage.ADMINISTRATOR_PREFERENCES_PARAM)).thenReturn(null);
    when(containerPortletInfo.getInitParameter("layout-instance-edit-mode")).thenReturn(instanceEditModeParameter);
    when(containerCapabilitiesInfo.getModes(org.gatein.common.net.media.MediaType.create("text/html"))).thenReturn(modes);

    return portletStorage.getPortletDescriptor(PORTLET_NAME);
  }

}
