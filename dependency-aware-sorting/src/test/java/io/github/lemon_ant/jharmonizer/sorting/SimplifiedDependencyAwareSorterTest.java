// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.sorting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Tests for {@link SimplifiedDependencyAwareSorter}.
 *
 * <p>Inherits all shared tests from {@link AbstractDependencyAwareSortingTest} and adds
 * validation tests specific to the simplified constraints:</p>
 * <ul>
 *   <li>Group members must not participate in any dependency</li>
 * </ul>
 */
class SimplifiedDependencyAwareSorterTest extends AbstractDependencyAwareSortingTest {

    @Test
    void sort_groupMemberIsDependent_throwsSortingException() {
        // Given
        List<SortableTypeMember> members = staticItems("alpha", "beta", "gamma");
        Groups<SortableTypeMember> groups = grouping(new String[] {"alpha", "beta"});
        Dependencies<SortableTypeMember> dependencies = deps("gamma", "alpha");

        // When
        Throwable thrown = catchThrowable(() ->
                SimplifiedDependencyAwareSorter.sort(members, groups, dependencies, SortableTypeMember.DEFAULT_ORDER));

        // Then
        assertThat(thrown)
                .isInstanceOf(SortingException.class)
                .hasMessageContaining("alpha")
                .hasMessageContaining("dependent");
    }

    // --- simplified constraint validations --- //

    @Test
    void sort_groupMemberIsProvider_throwsSortingException() {
        // Given
        List<SortableTypeMember> members = staticItems("alpha", "beta", "gamma");
        Groups<SortableTypeMember> groups = grouping(new String[] {"alpha", "beta"});
        Dependencies<SortableTypeMember> dependencies = deps("alpha", "gamma");

        // When
        Throwable thrown = catchThrowable(() ->
                SimplifiedDependencyAwareSorter.sort(members, groups, dependencies, SortableTypeMember.DEFAULT_ORDER));

        // Then
        assertThat(thrown)
                .isInstanceOf(SortingException.class)
                .hasMessageContaining("alpha")
                .hasMessageContaining("provider");
    }

    @Test
    void sort_groupSizeOfFour_returnsMembersGroupedAndSorted() {
        // Given
        List<SortableTypeMember> members = staticItems("delta", "charlie", "bravo", "alpha", "echo");
        Groups<SortableTypeMember> groups = grouping(new String[] {"delta", "charlie", "bravo", "alpha"});

        // When
        List<SortableTypeMember> result = SimplifiedDependencyAwareSorter.sort(
                members, groups, Dependencies.empty(), SortableTypeMember.DEFAULT_ORDER);

        // Then
        assertThat(names(result)).containsExactly("alpha", "bravo", "charlie", "delta", "echo");
    }

    @Test
    void sort_groupsAndDepsOnDisjointMembers_noExceptionAndBothConstraintsHonoured() {
        // Given
        List<SortableTypeMember> members = staticItems("delta", "gamma", "beta", "alpha");
        Groups<SortableTypeMember> groups = grouping(new String[] {"alpha", "beta"});
        Dependencies<SortableTypeMember> dependencies = deps("gamma", "delta");

        // When
        List<SortableTypeMember> result =
                SimplifiedDependencyAwareSorter.sort(members, groups, dependencies, SortableTypeMember.DEFAULT_ORDER);

        // Then
        List<String> resultNames = names(result);
        assertThat(resultNames.indexOf("alpha")).isLessThan(resultNames.indexOf("beta"));
        assertThat(resultNames.indexOf("gamma")).isLessThan(resultNames.indexOf("delta"));
    }

    @Test
    void sort_largeGroup_returnsMembersGroupedAndSorted() {
        // Given
        List<SortableTypeMember> members = staticItems("a", "b", "c", "d", "e");
        Groups<SortableTypeMember> groups = grouping(new String[] {"a", "b", "c", "d", "e"});

        // When
        List<SortableTypeMember> result = SimplifiedDependencyAwareSorter.sort(
                members, groups, Dependencies.empty(), SortableTypeMember.DEFAULT_ORDER);

        // Then
        assertThat(names(result)).containsExactly("a", "b", "c", "d", "e");
    }

    @Test
    void sort_multipleGroupsWithDepsOnSingletons_allConstraintsHonoured() {
        // Given
        List<SortableTypeMember> members = staticItems("f", "e", "d", "c", "b", "a");
        Groups<SortableTypeMember> groups = grouping(new String[] {"a", "b"}, new String[] {"e", "f"});
        Dependencies<SortableTypeMember> dependencies = deps("d", "c");

        // When
        List<SortableTypeMember> result =
                SimplifiedDependencyAwareSorter.sort(members, groups, dependencies, SortableTypeMember.DEFAULT_ORDER);

        // Then
        List<String> resultNames = names(result);
        assertThat(resultNames.indexOf("a")).isLessThan(resultNames.indexOf("b"));
        assertThat(resultNames.indexOf("e")).isLessThan(resultNames.indexOf("f"));
        assertThat(resultNames.indexOf("d")).isLessThan(resultNames.indexOf("c"));
    }

    @Test
    void sort_nullComparator_throwsNullPointerException() {
        // When
        Throwable thrown = catchThrowable(
                () -> SimplifiedDependencyAwareSorter.sort(List.of(), Groups.empty(), Dependencies.empty(), null));

        // Then
        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @Test
    void sort_nullDependencies_throwsNullPointerException() {
        // When
        Throwable thrown = catchThrowable(() -> SimplifiedDependencyAwareSorter.sort(
                List.of(), Groups.empty(), null, SortableTypeMember.DEFAULT_ORDER));

        // Then
        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    @Test
    void sort_nullGroups_throwsNullPointerException() {
        // When
        Throwable thrown = catchThrowable(() -> SimplifiedDependencyAwareSorter.sort(
                List.of(), null, Dependencies.empty(), SortableTypeMember.DEFAULT_ORDER));

        // Then
        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    // --- null-argument guards --- //

    @Test
    void sort_nullItems_throwsNullPointerException() {
        // When
        Throwable thrown = catchThrowable(() -> SimplifiedDependencyAwareSorter.sort(
                null, Groups.empty(), Dependencies.empty(), SortableTypeMember.DEFAULT_ORDER));

        // Then
        assertThat(thrown).isInstanceOf(NullPointerException.class);
    }

    // --------------------------------------------------------- sort impl --- //

    @Override
    List<SortableTypeMember> sort(
            List<SortableTypeMember> members,
            Groups<SortableTypeMember> groups,
            Dependencies<SortableTypeMember> dependencies) {
        return SimplifiedDependencyAwareSorter.sort(members, groups, dependencies, SortableTypeMember.DEFAULT_ORDER);
    }

    @Override
    List<SortableTypeMember> sort(
            List<SortableTypeMember> members,
            Groups<SortableTypeMember> groups,
            Dependencies<SortableTypeMember> dependencies,
            Comparator<SortableTypeMember> comparator) {
        return SimplifiedDependencyAwareSorter.sort(members, groups, dependencies, comparator);
    }
}
