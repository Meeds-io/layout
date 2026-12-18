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
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.service.injection;

import jakarta.annotation.PostConstruct;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Service;

import io.meeds.layout.plugin.PortletInstancePreferencePlugin;
import io.meeds.layout.service.PortletInstanceService;

/**
 * Names to PortletInstanceService the plugins collected as beans, which it
 * reads at the first lookup of a window's preferences: no plugin is asked
 * anything at start, since a plugin another add-on's context contributes is
 * created by its first call. A class of its own to avoid having cyclic
 * dependency: PortletInstanceService -> Plugins -> Service Layer Components ->
 * PortletInstanceService
 */
@Service
public class PortletInstancePreferencePluginService implements ApplicationContextAware {

  @Autowired
  private PortletInstanceService portletInstanceService;

  private ApplicationContext     applicationContext;

  @PostConstruct
  public void init() {
    portletInstanceService.setCollectedPreferencePlugins(() -> applicationContext.getBeansOfType(PortletInstancePreferencePlugin.class));
  }

  @Override
  public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
    this.applicationContext = applicationContext;
  }

}
