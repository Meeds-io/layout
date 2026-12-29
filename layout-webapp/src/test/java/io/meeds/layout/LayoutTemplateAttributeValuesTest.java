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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.MockedStatic;

import org.exoplatform.commons.utils.HTMLEntityEncoder;
import org.exoplatform.groovyscript.GroovyTemplate;
import org.exoplatform.portal.application.PortalRequestContext;
import org.exoplatform.portal.webui.application.UIPortlet;
import org.exoplatform.portal.webui.container.UIContainer;
import org.exoplatform.portal.webui.page.UIPage;
import org.exoplatform.portal.webui.portal.UIPortal;
import org.exoplatform.web.application.JavascriptManager;
import org.exoplatform.webui.core.lifecycle.WebuiBindingContext;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Renders the two page layout templates, as shipped, and reads back with an HTML
 * parser the style name they give to the page and the addresses they preload.
 */
class LayoutTemplateAttributeValuesTest {

  private static final Path   TEMPLATES   = Path.of("src/main/webapp/groovy/portal/webui/container");

  private static final String PAGE_URI    = "/portal/intranet/home";

  private static final long   SITE_ID     = 12L;

  private static final String PAGE_LAYOUT = "UIPageLayout.gtmpl";

  private static final String SITE_LAYOUT = "UISiteLayout.gtmpl";

  @ParameterizedTest
  @MethodSource("styleNames")
  void theStyleNameIsReadBackFromBothLayouts(String styleName) throws Exception {
    // the portal gives the style name written for an attribute
    String written = HTMLEntityEncoder.getInstance().encodeHTML(styleName);
    for (String template : List.of(PAGE_LAYOUT, SITE_LAYOUT)) {
      assertStyleName(render(template, written, PAGE_URI, "12"), styleName);
    }
  }

  @ParameterizedTest
  @CsvSource({ "it's", "o'clock first-class" })
  void theStyleNameIsBetweenDoubleQuotes(String styleName) throws Exception {
    for (String template : List.of(PAGE_LAYOUT, SITE_LAYOUT)) {
      assertStyleName(render(template, styleName, PAGE_URI, "12"), styleName);
    }
  }

  @ParameterizedTest
  @CsvSource({ "UIPageLayout.gtmpl", "UISiteLayout.gtmpl" })
  void aLayoutWithoutStyleNameHasNoClass(String template) throws Exception {
    Element layout = render(template, null, PAGE_URI, "12").getElementById("PageLayout");

    assertEquals(List.of("id"), keys(layout));
  }

  @ParameterizedTest
  @MethodSource("windowIds")
  void thePreloadedAddressHoldsTheWindowId(String windowId) throws Exception {
    assertPreload(render(PAGE_LAYOUT, null, PAGE_URI, windowId), PAGE_URI, windowId, true);
    assertPreload(render(SITE_LAYOUT, null, PAGE_URI, windowId), PAGE_URI, windowId, false);
  }

  @ParameterizedTest
  @MethodSource("requestAddresses")
  void thePreloadedAddressHoldsTheRequestAddress(String name) throws Exception {
    String requestUri = "/portal/intranet/" + name;

    assertPreload(render(PAGE_LAYOUT, null, requestUri, "12"), requestUri, "12", true);
    assertPreload(render(SITE_LAYOUT, null, requestUri, "12"), requestUri, "12", false);
  }

  static String[] styleNames() {
    return new String[] {
                          "layout-sticky-section",
                          "ms-5 me-15",
                          "50\" wide",
                          "R&D",
                          "R&amp;D",
                          "it's",
                          "a<b",
                          "élève 中文"
    };
  }

  static String[] windowIds() {
    // the storage id, or else a configured id the portal keeps as it is
    return new String[] {
                          "12",
                          "my-id_1.a:b",
                          "élève"
    };
  }

  static String[] requestAddresses() {
    return new String[] {
                          "home",
                          "50\" wide",
                          "R&D",
                          "R&amp;D",
                          "it's",
                          "a<b",
                          "élève"
    };
  }

  private void assertStyleName(Document document, String styleName) {
    Element layout = document.getElementById("PageLayout");

    assertEquals(styleName, layout.attr("class"), document.outerHtml());
    assertEquals(List.of("id", "class"), keys(layout), document.outerHtml());
  }

  private void assertPreload(Document document, String requestUri, String windowId, boolean maximized) {
    // The page layout also preloads its own content, from another address
    List<Element> links = document.select("link:not([href^=/layout/rest/pages/layout])");

    assertEquals(1, links.size(), document.outerHtml());
    Element link = links.get(0);
    assertEquals(List.of("rel", "as", "href", "crossorigin"), keys(link), document.outerHtml());
    assertEquals(requestUri + "?maximizedPortletId=" + windowId + "&showMaxWindow=" + maximized
        + "&hideSharedLayout=true&maximizedPortletMode=VIEW", link.attr("href"), document.outerHtml());
  }

  private static List<String> keys(Element element) {
    return element.attributes().asList().stream().map(attribute -> attribute.getKey()).toList();
  }

  private Document render(String template, String styleName, String requestUri, String windowId) throws Exception {
    UIPortlet uiPortlet = mock(UIPortlet.class);
    when(uiPortlet.getId()).thenReturn(windowId);
    UIPage uiPage = mock(UIPage.class);
    when(uiPage.getPageId()).thenReturn("portal::intranet::home");
    doAnswer(i -> i.<List<UIPortlet>> getArgument(0).add(uiPortlet)).when(uiPage).findComponentOfType(any(), any());
    UIPortal uiPortal = mock(UIPortal.class);
    doAnswer(i -> i.<List<UIPortlet>> getArgument(0).add(uiPortlet)).when(uiPortal).findComponentOfType(any(), any());
    HttpServletRequest request = mock(HttpServletRequest.class);
    when(request.getRequestURI()).thenReturn(requestUri);
    PortalRequestContext requestContext = mock(PortalRequestContext.class);
    when(requestContext.getRequest()).thenReturn(request);
    when(requestContext.getUiPage()).thenReturn(uiPage);
    when(requestContext.getUiPortal()).thenReturn(uiPortal);
    when(requestContext.getSiteId()).thenReturn(SITE_ID);
    when(requestContext.getJavascriptManager()).thenReturn(mock(JavascriptManager.class));
    WebuiBindingContext bindingContext = mock(WebuiBindingContext.class);
    when(bindingContext.getRequestContext()).thenReturn(requestContext);
    UIContainer uiContainer = mock(UIContainer.class);
    when(uiContainer.getCssClass()).thenReturn(styleName);

    try (MockedStatic<PortalRequestContext> current = mockStatic(PortalRequestContext.class)) {
      current.when(PortalRequestContext::getCurrentInstance).thenReturn(requestContext);

      GroovyTemplate groovyTemplate =
                                    new GroovyTemplate(Files.readString(TEMPLATES.resolve(template), StandardCharsets.UTF_8));
      Map<String, Object> binding = new HashMap<>();
      binding.put("_ctx", bindingContext);
      binding.put("uicomponent", uiContainer);
      StringWriter writer = new StringWriter();
      groovyTemplate.render(writer, binding);
      return Jsoup.parseBodyFragment(writer.toString());
    }
  }

}
