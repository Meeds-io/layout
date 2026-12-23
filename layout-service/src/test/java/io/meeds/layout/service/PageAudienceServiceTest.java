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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.context.ApplicationContext;

import org.exoplatform.portal.mop.page.PageKey;

import io.meeds.layout.model.AudienceAccess;
import io.meeds.layout.plugin.PageAudiencePlugin;

@ExtendWith(MockitoExtension.class)
class PageAudienceServiceTest {

  private static final PageKey PAGE = PageKey.parse("portal::newsletters::nl3_live");

  @Mock
  private ApplicationContext   applicationContext;

  @Mock
  private PageAudiencePlugin   first;

  @Mock
  private PageAudiencePlugin   second;

  private PageAudienceService  pageAudienceService;

  @BeforeEach
  void setUp() {
    pageAudienceService = new PageAudienceService();
    pageAudienceService.setApplicationContext(applicationContext);
  }

  @Test
  void thePluginsAreAskedInTheOrderOfTheirBeansUntilOneAnswers() {
    AudienceAccess access = AudienceAccess.editor("mary");
    when(applicationContext.getBeanNamesForType(PageAudiencePlugin.class)).thenReturn(new String[] { "first", "second" });
    when(applicationContext.getBean("first", PageAudiencePlugin.class)).thenReturn(first);
    when(applicationContext.getBean("second", PageAudiencePlugin.class)).thenReturn(second);
    when(second.getAudienceAccess(PAGE, "mary")).thenReturn(access);

    assertSame(access, pageAudienceService.getAudienceAccess(PAGE, "mary"));
    verify(first).getAudienceAccess(PAGE, "mary");

    // Each plugin is read once
    assertSame(access, pageAudienceService.getAudienceAccess(PAGE, "mary"));
    verify(applicationContext, times(1)).getBean("second", PageAudiencePlugin.class);
  }

  /**
   * A plugin that fails could have answered for the page: the answer is what
   * all users open, never the requester's own view, and no later plugin is
   * asked
   */
  @Test
  void aPluginThatFailsMakesTheAnswerWhatAllUsersOpen() {
    when(applicationContext.getBeanNamesForType(PageAudiencePlugin.class)).thenReturn(new String[] { "first", "second" });
    when(applicationContext.getBean("first", PageAudiencePlugin.class)).thenReturn(first);
    when(first.getAudienceAccess(PAGE, "mary")).thenThrow(new IllegalStateException("failing plugin"));
    // A later plugin that would answer is not asked: lenient, never reached
    lenient().when(applicationContext.getBean("second", PageAudiencePlugin.class)).thenReturn(second);
    lenient().when(second.getAudienceAccess(PAGE, "mary")).thenReturn(AudienceAccess.editor("mary"));

    AudienceAccess access = pageAudienceService.getAudienceAccess(PAGE, "mary");
    assertSame(PageAudienceService.FAILED_ANSWER, access);
    assertTrue(access.isEveryUserRecipient());
    assertFalse(access.recipientsAccess().noUserRecipientOutside(4L));
    assertTrue(PageAudienceService.isFailed(access));
    assertFalse(PageAudienceService.isFailed(AudienceAccess.everyUserRecipient(spaceId -> false)), "a plugin's own answer");
    verify(second, never()).getAudienceAccess(PAGE, "mary");
  }

  @Test
  void aPluginThatCannotBeReadMakesTheAnswerWhatAllUsersOpenAndIsReadAgainAtTheNextLookup() {
    when(applicationContext.getBeanNamesForType(PageAudiencePlugin.class)).thenReturn(new String[] { "first" });
    when(applicationContext.getBean("first", PageAudiencePlugin.class)).thenThrow(new BeanCreationException("first"))
                                                                     .thenReturn(first);
    AudienceAccess access = AudienceAccess.editor("mary");
    when(first.getAudienceAccess(PAGE, "mary")).thenReturn(access);

    assertSame(PageAudienceService.FAILED_ANSWER, pageAudienceService.getAudienceAccess(PAGE, "mary"));
    assertSame(access, pageAudienceService.getAudienceAccess(PAGE, "mary"));
  }

  @Test
  void noPluginOrNoPageAnswersNothing() {
    when(applicationContext.getBeanNamesForType(PageAudiencePlugin.class)).thenReturn(new String[0]);

    assertNull(pageAudienceService.getAudienceAccess(PAGE, "mary"));
    assertNull(pageAudienceService.getAudienceAccess(null, "mary"));
    verify(applicationContext, times(1)).getBeanNamesForType(PageAudiencePlugin.class);
    verifyNoInteractions(first);
  }

  @Test
  void anEditorsAccessIsNotEveryUserRecipients() {
    assertFalse(AudienceAccess.editor("mary").isEveryUserRecipient());
    assertTrue(AudienceAccess.everyUserRecipient(spaceId -> false).isEveryUserRecipient());
  }

}
