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
package io.meeds.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONTokener;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.MockedStatic;

import org.exoplatform.groovyscript.GroovyTemplate;
import org.exoplatform.portal.application.PortalRequestContext;
import org.exoplatform.portal.webui.container.UIContainer;
import org.exoplatform.portal.webui.page.UIPage;
import org.exoplatform.portal.webui.portal.UIPortal;
import org.exoplatform.web.application.JavascriptManager;
import org.exoplatform.webui.core.lifecycle.WebuiBindingContext;

/**
 * Renders the two page layout templates, as shipped, and reads back the page key
 * their script gives to the application.
 */
class LayoutTemplateScriptValuesTest {

  private static final Path    TEMPLATES = Path.of("src/main/webapp/groovy/portal/webui/container");

  // the script string printed as the first argument, and what follows it
  private static final Pattern INIT      = Pattern.compile("app\\.init\\((\".*\")(.*?)\\)\\);");

  private static final long    SITE_ID   = 12L;

  @ParameterizedTest
  @MethodSource("pageKeys")
  void thePageLayoutScriptReceivesThePageKey(String pageKey) throws Exception {
    assertPageKeyReadBack(render("UIPageLayout.gtmpl", pageKey), pageKey, "");
  }

  @ParameterizedTest
  @MethodSource("pageKeys")
  void theSiteLayoutScriptReceivesThePageKeyAndTheSite(String pageKey) throws Exception {
    assertPageKeyReadBack(render("UISiteLayout.gtmpl", pageKey), pageKey, ", " + SITE_ID);
  }

  static String[] pageKeys() {
    return new String[] {
                          "portal::global::home",
                          "group::/spaces/marketing::Home_5e1c9a44-0b7c-4b59-9a3a-0c1b2d3e4f50",
                          "portal::global::l'équipe \"Core\" \\ RH",
                          "portal::global::a < b",
                          "portal::global::two\nlines"
    };
  }

  private void assertPageKeyReadBack(String output, String pageKey, String otherArguments) {
    Matcher init = INIT.matcher(output);
    assertTrue(init.find(), output);
    String literal = init.group(1);
    assertFalse(literal.contains("<"), literal);
    JSONTokener tokener = new JSONTokener(literal);
    assertEquals(pageKey, tokener.nextValue(), literal);
    assertFalse(tokener.more(), literal);
    assertEquals(otherArguments, init.group(2), output);
  }

  private String render(String template, String pageKey) throws Exception {
    UIPage uiPage = mock(UIPage.class);
    when(uiPage.getPageId()).thenReturn(pageKey);
    PortalRequestContext requestContext = mock(PortalRequestContext.class);
    when(requestContext.getUiPage()).thenReturn(uiPage);
    when(requestContext.getUiPortal()).thenReturn(mock(UIPortal.class));
    when(requestContext.getSiteId()).thenReturn(SITE_ID);
    when(requestContext.getJavascriptManager()).thenReturn(mock(JavascriptManager.class));
    WebuiBindingContext bindingContext = mock(WebuiBindingContext.class);
    when(bindingContext.getRequestContext()).thenReturn(requestContext);

    try (MockedStatic<PortalRequestContext> current = mockStatic(PortalRequestContext.class)) {
      current.when(PortalRequestContext::getCurrentInstance).thenReturn(requestContext);

      GroovyTemplate groovyTemplate =
                                    new GroovyTemplate(Files.readString(TEMPLATES.resolve(template), StandardCharsets.UTF_8));
      Map<String, Object> binding = new HashMap<>();
      binding.put("_ctx", bindingContext);
      binding.put("uicomponent", mock(UIContainer.class));
      StringWriter writer = new StringWriter();
      groovyTemplate.render(writer, binding);
      return writer.toString();
    }
  }

}
