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
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import io.meeds.layout.model.EmailBlock;
import io.meeds.layout.model.EmailListedItem;
import io.meeds.layout.model.EmailRenderContext;
import io.meeds.layout.model.EmailRendererSettingContext;
import io.meeds.layout.plugin.EmailRendererPlugin;

/**
 * An application that keys no CMS setting contributes a renderer naming no
 * setting type: it is found by its application key, never by a setting type,
 * and its setting methods are not offered.
 */
@SpringBootTest(classes = { EmailRendererService.class, EmailRendererKeylessTest.RendererConfiguration.class })
class EmailRendererKeylessTest {

  @Autowired
  private EmailRendererService emailRendererService;

  @Autowired
  private EmailRendererPlugin  activityListRenderer;

  @TestConfiguration
  static class RendererConfiguration {

    @Bean
    EmailRendererPlugin activityListRenderer() {
      return () -> "content/ActivityList";
    }
  }

  @Test
  void shouldFindAKeylessRendererByItsApplicationKeyOnly() {
    assertSame(activityListRenderer, emailRendererService.getRenderer("content/ActivityList"));
    assertNull(activityListRenderer.getSettingType());
    assertNull(emailRendererService.getRendererBySettingType(null));
    assertNull(emailRendererService.getRendererBySettingType(""));
  }

  @Test
  void shouldOfferNoSettingMethodOnAKeylessRenderer() {
    EmailRendererSettingContext context = new EmailRendererSettingContext("Untitled-1-x", Map.of(), "portal::site::page", 0, null, 1);

    assertEquals("content/ActivityList keys no setting",
                 assertThrows(UnsupportedOperationException.class, () -> activityListRenderer.createSetting(context)).getMessage());
    assertThrows(UnsupportedOperationException.class, () -> activityListRenderer.copySetting("Untitled-1-y", context));
    assertThrows(UnsupportedOperationException.class, () -> activityListRenderer.getSettingPageReference("Untitled-1-y"));
    assertEquals("content/ActivityList keys no setting",
                 assertThrows(UnsupportedOperationException.class,
                              () -> activityListRenderer.deleteSetting("Untitled-1-y", null)).getMessage());
  }

  /** Asked of every renderer when a page's unused content is looked for: none, never a refusal */
  @Test
  void shouldListNoSettingOfAPageByDefault() {
    assertEquals(List.of(), activityListRenderer.getSettingNames("portal::site::page"));
  }

  /** An application whose renderer renders nothing is left out of the email, never a refusal of the whole email */
  @Test
  void shouldRenderNoBlockByDefault() throws Exception {
    assertNull(activityListRenderer.render(new EmailRenderContext(null, Locale.ENGLISH, "https://platform.example", null, null)));
  }

  @Test
  void shouldGiveARendererNoNullPreferencesNorPictures() {
    assertEquals(Map.of(), new EmailRenderContext(null, Locale.ENGLISH, "https://platform.example", null, null).preferences());
    assertEquals(List.of(), new EmailBlock("<p>Hello</p>", "Hello", null).pictures());
  }

  /** The newsletter module checks who may open each listed content: a block that says nothing of it lists none */
  @Test
  void shouldTellWhoMayOpenEachListedContent() {
    assertEquals(List.of(), new EmailBlock("<p>Hello</p>", "Hello", List.of("Title"), null).listed());
    assertEquals(List.of(new EmailListedItem("news", "1", true, 0),
                         new EmailListedItem("activity", "2", false, 5),
                         new EmailListedItem("activity", "3", false, 0)),
                 new EmailBlock("<p>Hello</p>",
                                null,
                                null,
                                null,
                                List.of(EmailListedItem.ofAllUsers("news", "1"),
                                        EmailListedItem.ofSpace("activity", "2", 5),
                                        EmailListedItem.ofNoUser("activity", "3"))).listed());
  }

}
