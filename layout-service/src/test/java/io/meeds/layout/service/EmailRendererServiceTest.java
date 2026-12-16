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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.test.annotation.DirtiesContext;

import io.meeds.layout.model.EmailRendererSettingContext;
import io.meeds.layout.plugin.EmailRendererPlugin;

/**
 * The renderers are read at the first lookup, never at the context's start:
 * one that cannot be created, or whose bridged target fails at its first call,
 * is left out without failing the context or the others, and read again at the
 * next lookup.
 */
@SpringBootTest(classes = { EmailRendererService.class, EmailRendererServiceTest.RendererConfiguration.class })
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class EmailRendererServiceTest {

  @Autowired
  private EmailRendererService emailRendererService;

  @Autowired
  private EmailRendererPlugin  imageRenderer;

  @Autowired
  private Attempts             attempts;

  /** The calls made to the two failing renderers, one count per context */
  static class Attempts {
    private final AtomicInteger creations = new AtomicInteger();

    private final AtomicInteger keyReads  = new AtomicInteger();
  }

  @TestConfiguration
  static class RendererConfiguration {

    @Bean
    Attempts attempts() {
      return new Attempts();
    }

    @Bean
    EmailRendererPlugin imageRenderer() {
      return new TestRenderer("content/Image", "imagePortlet");
    }

    /** Fails at its creation once, as a bridged bean of a broken context */
    @Bean
    @Lazy
    EmailRendererPlugin blockRenderer(Attempts attempts) {
      if (attempts.creations.getAndIncrement() == 0) {
        throw new IllegalStateException("context not ready");
      }
      return new TestRenderer("notes/NotePageView", "notePage");
    }

    /** Created, but its first call fails, as a bridged target */
    @Bean
    @Lazy
    EmailRendererPlugin linksRenderer(Attempts attempts) {
      return new TestRenderer("content/Links", "link-settings") {
        @Override
        public String getApplicationKey() {
          if (attempts.keyReads.getAndIncrement() == 0) {
            throw new IllegalStateException("target not created");
          }
          return super.getApplicationKey();
        }
      };
    }
  }

  @Test
  void shouldLeaveOutARendererThatCannotBeReadAndReadItAgainAtTheNextLookup() {
    assertEquals(List.of(imageRenderer), emailRendererService.getRenderers());

    assertEquals("notes/NotePageView", emailRendererService.getRenderer("notes/NotePageView").getApplicationKey());
    assertEquals("content/Links", emailRendererService.getRenderer("content/Links").getApplicationKey());
    assertEquals(3, emailRendererService.getRenderers().size());
  }

  @Test
  void shouldFindARendererByItsSettingType() {
    assertSame(imageRenderer, emailRendererService.getRendererBySettingType("imagePortlet"));
    assertNull(emailRendererService.getRendererBySettingType("unknown"));
    assertEquals("notes/NotePageView", emailRendererService.getRendererBySettingType("notePage").getApplicationKey());
  }

  @Test
  void shouldReadNoRendererAtTheContextsStart() {
    assertEquals(0, attempts.creations.get());
    assertEquals(0, attempts.keyReads.get());
    emailRendererService.getRenderer("content/Image");
    assertEquals(1, attempts.creations.get());
    assertEquals(1, attempts.keyReads.get());
  }

  private static class TestRenderer implements EmailRendererPlugin {

    private final String applicationKey;

    private final String settingType;

    TestRenderer(String applicationKey, String settingType) {
      this.applicationKey = applicationKey;
      this.settingType = settingType;
    }

    @Override
    public String getApplicationKey() {
      return applicationKey;
    }

    @Override
    public String getSettingType() {
      return settingType;
    }

    @Override
    public String getSettingPageReference(String settingName) {
      return null;
    }

    @Override
    public String createSetting(EmailRendererSettingContext context) {
      return null;
    }

    @Override
    public String copySetting(String sourceSettingName, EmailRendererSettingContext context) {
      return null;
    }
  }

}
