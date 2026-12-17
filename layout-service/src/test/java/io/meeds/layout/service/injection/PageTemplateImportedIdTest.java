/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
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
package io.meeds.layout.service.injection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.api.settings.SettingValue;

/**
 * The page template a shipped descriptor imported, read on a service no
 * context started: a started one imports its descriptors on a thread of its
 * own, which calls the settings a test would be stubbing at the same time.
 */
@ExtendWith(MockitoExtension.class)
class PageTemplateImportedIdTest {

  @Mock
  private SettingService            settingService;

  @InjectMocks
  private PageTemplateImportService pageTemplateImportService;

  @Test
  void shouldAnswerThePageTemplateAShippedDescriptorImported() {
    lenient().doReturn(SettingValue.create("12"))
             .when(settingService)
             .get(argThat(context -> context != null && "PAGE_TEMPLATE".equals(context.getId())),
                  argThat(scope -> scope != null && "PAGE_TEMPLATE_IMPORT".equals(scope.getId())),
                  eq("newsletter"));

    assertEquals(12L, pageTemplateImportService.getImportedPageTemplateId("newsletter"));
    assertEquals(0L, pageTemplateImportService.getImportedPageTemplateId("unknown"));
  }

}
