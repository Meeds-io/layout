/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.plugin.settings;

import static io.meeds.layout.util.ApplicationSettingsUtils.booleanSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.enumSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.integerSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.listSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.notAccepted;
import static io.meeds.layout.util.ApplicationSettingsUtils.objectSchema;
import static io.meeds.layout.util.ApplicationSettingsUtils.toBoolean;
import static io.meeds.layout.util.ApplicationSettingsUtils.toIds;
import static io.meeds.layout.util.ApplicationSettingsUtils.toTranslations;
import static io.meeds.layout.util.ApplicationSettingsUtils.toValue;
import static io.meeds.layout.util.ApplicationSettingsUtils.toValues;
import static io.meeds.layout.util.ApplicationSettingsUtils.translationsSchema;
import static io.meeds.social.search.model.SearchFieldSettings.MAX_FILTER_VALUES;
import static io.meeds.social.search.model.SearchFieldSettings.MAX_PLACEHOLDER_LENGTH;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.social.core.search.SearchService;
import org.exoplatform.social.core.space.model.Space;
import org.exoplatform.social.core.space.spi.SpaceService;

import io.meeds.social.search.model.SearchFieldSettings;
import io.meeds.social.search.model.SearchFieldSpace;
import io.meeds.social.search.plugin.SearchFieldHiddenApplicationPlugin;

/**
 * Configures a Search field window as its settings drawer does
 */
@Component
public class SearchFieldSettingsPlugin extends JsonPreferenceSettingsPlugin<SearchFieldSettings> {

  public static final String SPACE_IDS        = "space_ids";

  public static final String CONTENT_TYPES    = "content_types";

  public static final String PLACEHOLDER      = "placeholder";

  public static final String SHOW_FILTER_ICON = "show_filter_icon";

  public static final String OTHER_SPACES       = "other_spaces";

  public static final String OTHER_SPACES_COUNT = "other_spaces_count";

  public static final String KEEP               = "keep";

  public static final String REMOVE             = "remove";

  public static final String SPACE_NOT_FOUND  = "does not exist: space";

  @Autowired
  private SpaceService       spaceService;

  @Autowired
  private SearchService      searchService;

  @Override
  public String getPortletName() {
    return "SearchField";
  }

  @Override
  public Map<String, Object> getSettingsSchema() {
    Map<String, Object> properties = new LinkedHashMap<>();
    properties.put(SPACE_IDS,
                   listSchema("integer",
                              MAX_FILTER_VALUES,
                              "Ids of the spaces to search in, among the user's own spaces. The selected spaces the user"
                                  + " is not a member of are never listed and stay selected; [] searches everywhere when"
                                  + " other_spaces_count is 0 or other_spaces is remove"));
    properties.put(OTHER_SPACES_COUNT,
                   integerSchema(0,
                                 MAX_FILTER_VALUES,
                                 "Read only: number of selected spaces the user is not a member of, accepted unchanged"));
    properties.put(OTHER_SPACES,
                   enumSchema(List.of(KEEP, REMOVE),
                              "remove unselects the spaces counted in other_spaces_count; keep leaves them selected"));
    properties.put(CONTENT_TYPES,
                   listSchema("string",
                              MAX_FILTER_VALUES,
                              "Names of the search content types to search with; [] searches with all of them. A name the"
                                  + " platform does not offer is refused"));
    properties.put(PLACEHOLDER,
                   translationsSchema(MAX_PLACEHOLDER_LENGTH,
                                      "Text shown in the empty field per language tag, replacing every language, required in the"
                                          + " platform's default language; {} restores the one that follows the filters"));
    properties.put(SHOW_FILTER_ICON, booleanSchema("Shows the filter icon in the field"));
    properties.put(ALLOW_HIDING,
                   booleanSchema("Lets each user hide the search for themselves; false shows it again to those who hid it"));
    return objectSchema(properties, null);
  }

  @Override
  protected SearchFieldSettings parse(String json) {
    return SearchFieldSettings.parse(json);
  }

  @Override
  protected String getHiddenApplicationType() {
    return SearchFieldHiddenApplicationPlugin.APPLICATION_TYPE;
  }

  @Override
  protected boolean isHidingAllowed(SearchFieldSettings settings) {
    return settings.getAllowHiding();
  }

  @Override
  protected void setHidingAllowed(SearchFieldSettings settings, boolean allowed) {
    settings.setAllowHiding(allowed);
  }

  @Override
  protected Map<String, Object> toOptions(SearchFieldSettings settings, String username) {
    List<Long> memberSpaceIds = SearchFieldSpace.getMemberSpaceIds(settings.getSpaceIds(), spaceService, username);
    Map<String, Object> options = new LinkedHashMap<>();
    options.put(SPACE_IDS, memberSpaceIds);
    options.put(OTHER_SPACES_COUNT, SearchFieldSpace.getOtherSpaceIds(settings.getSpaceIds(), spaceService, username).size());
    options.put(OTHER_SPACES, KEEP);
    options.put(CONTENT_TYPES, settings.getContentTypes());
    options.put(PLACEHOLDER, settings.getPlaceholder() == null ? Map.of() : settings.getPlaceholder());
    options.put(SHOW_FILTER_ICON, settings.getShowFilterIcon());
    options.put(ALLOW_HIDING, settings.getAllowHiding());
    return options;
  }

  @Override
  protected SearchFieldSettings merge(SearchFieldSettings stored,
                                      Map<String, Object> options,
                                      String username) throws ObjectNotFoundException {
    SearchFieldSettings settings = new SearchFieldSettings(stored.getSpaceIds(),
                                                           stored.getContentTypes(),
                                                           stored.getPlaceholder(),
                                                           stored.getShowFilterIcon(),
                                                           stored.getAllowHiding());
    List<Long> memberSpaceIds = SearchFieldSpace.getMemberSpaceIds(stored.getSpaceIds(), spaceService, username);
    List<Long> otherSpaceIds = SearchFieldSpace.getOtherSpaceIds(stored.getSpaceIds(), spaceService, username);
    List<Long> chosenSpaceIds = memberSpaceIds;
    String otherSpaces = KEEP;
    for (Map.Entry<String, Object> entry : options.entrySet()) {
      String option = entry.getKey();
      Object value = entry.getValue();
      switch (option) {
      case SPACE_IDS -> chosenSpaceIds = toSpaceIds(value, username);
      case OTHER_SPACES -> otherSpaces = toValue(value, option, List.of(KEEP, REMOVE));
      case OTHER_SPACES_COUNT -> checkOtherSpacesCount(value, otherSpaceIds.size());
      case CONTENT_TYPES ->
        settings.setContentTypes(toValues(value, option, MAX_FILTER_VALUES, getContentTypes(stored.getContentTypes(), username)));
      case PLACEHOLDER -> settings.setPlaceholder(toPlaceholder(stored.getPlaceholder(), value));
      case SHOW_FILTER_ICON -> settings.setShowFilterIcon(toBoolean(value, option));
      case ALLOW_HIDING -> settings.setAllowHiding(toBoolean(value, option));
      default -> throw notAccepted(option);
      }
    }
    if (options.containsKey(SPACE_IDS) || REMOVE.equals(otherSpaces)) {
      settings.setSpaceIds(chosenSpaceIds);
      if (KEEP.equals(otherSpaces)) {
        try {
          settings.keepOtherSpaces(stored.getSpaceIds(), memberSpaceIds, otherSpaceIds);
        } catch (IllegalArgumentException e) {
          throw notAccepted(SPACE_IDS);
        }
      }
    }
    return settings;
  }

  private void checkOtherSpacesCount(Object value, int count) {
    if (!(value instanceof Number number) || number.longValue() != count) {
      throw notAccepted(OTHER_SPACES_COUNT);
    }
  }

  /**
   * A space the user is not a member of is answered as a missing one, so that
   * the refusal never tells that it exists, even a selected one
   */
  private List<Long> toSpaceIds(Object value, String username) throws ObjectNotFoundException {
    List<Long> spaceIds = toIds(value, SPACE_IDS, MAX_FILTER_VALUES);
    for (Long spaceId : spaceIds) {
      Space space = spaceService.getSpaceById(spaceId);
      if (space == null || !spaceService.isMember(space, username)) {
        throw new ObjectNotFoundException(SPACE_NOT_FOUND);
      }
    }
    return spaceIds;
  }

  private Set<String> getContentTypes(List<String> stored, String username) {
    Set<String> contentTypes = new HashSet<>(stored);
    searchService.getEnabledConnectors(username).forEach(connector -> contentTypes.add(connector.getName()));
    return contentTypes;
  }

  private Map<String, String> toPlaceholder(Map<String, String> stored, Object value) {
    Map<String, String> placeholder = toTranslations(value, PLACEHOLDER, MAX_PLACEHOLDER_LENGTH, getLanguages(stored));
    if (placeholder.isEmpty()) {
      return null; // NOSONAR the settings hold null for the default placeholder
    } else if (!Objects.equals(placeholder, stored) && !placeholder.containsKey(getDefaultLanguage())) {
      throw notAccepted(PLACEHOLDER);
    }
    return placeholder;
  }

}
