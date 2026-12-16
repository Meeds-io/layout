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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Service;

import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.layout.model.EmailRendererEntry;
import io.meeds.layout.plugin.EmailRendererPlugin;

/**
 * Finds the {@link EmailRendererPlugin} of an application. The renderers are
 * other add-ons' beans, reached through the bridge, whose target is created at
 * their first call, ahead of their own context when that one has not finished:
 * they are read at the first lookup, never at layout's start, each in its own
 * try/catch, so one that cannot be created fails neither layout nor the
 * others, and is read again at the next lookup.
 */
@Service
public class EmailRendererService implements ApplicationContextAware {

  private static final Log                      LOG       = ExoLogger.getLogger(EmailRendererService.class);

  private final Map<String, EmailRendererEntry> renderers = new ConcurrentHashMap<>();

  private ApplicationContext                    applicationContext;

  /**
   * @param  applicationKey an application's content id
   * @return                its renderer, null when it has none
   */
  public EmailRendererPlugin getRenderer(String applicationKey) {
    return lookup().stream()
                   .filter(entry -> StringUtils.equals(entry.applicationKey(), applicationKey))
                   .map(EmailRendererEntry::plugin)
                   .findFirst()
                   .orElse(null);
  }

  /**
   * @param  settingType the type a renderer's settings are keyed by
   * @return             the renderer, null when none keys that type, a blank
   *                     type included
   */
  public EmailRendererPlugin getRendererBySettingType(String settingType) {
    if (StringUtils.isBlank(settingType)) {
      return null;
    }
    return lookup().stream()
                   .filter(entry -> StringUtils.equals(entry.settingType(), settingType))
                   .map(EmailRendererEntry::plugin)
                   .findFirst()
                   .orElse(null);
  }

  /**
   * @return every renderer that could be read
   */
  public List<EmailRendererPlugin> getRenderers() {
    return lookup().stream().map(EmailRendererEntry::plugin).toList();
  }

  @Override
  public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
    this.applicationContext = applicationContext;
  }

  private Collection<EmailRendererEntry> lookup() {
    for (String beanName : applicationContext.getBeanNamesForType(EmailRendererPlugin.class)) {
      if (!renderers.containsKey(beanName)) {
        EmailRendererEntry entry = read(beanName);
        if (entry != null) {
          renderers.put(beanName, entry);
        }
      }
    }
    return renderers.values();
  }

  private EmailRendererEntry read(String beanName) {
    try {
      EmailRendererPlugin plugin = applicationContext.getBean(beanName, EmailRendererPlugin.class);
      return new EmailRendererEntry(plugin,
                                    Objects.requireNonNull(plugin.getApplicationKey()),
                                    plugin.getSettingType());
    } catch (RuntimeException e) {
      LOG.error("Email renderer {} could not be read, its application has no renderer until the next lookup", beanName, e);
      return null;
    }
  }

}
