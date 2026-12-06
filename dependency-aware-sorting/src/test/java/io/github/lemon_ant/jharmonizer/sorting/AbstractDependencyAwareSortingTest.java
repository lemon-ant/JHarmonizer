// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.sorting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Shared test scenarios for any implementation of the dependency-aware sorting contract.
 *
 * <p>Subclasses must implement the two {@code sort} overloads. Every {@code @Test} method
 * in this class exercises behaviour that is valid under the
 * {@link SimplifiedDependencyAwareSorter} algorithm —
 * i.e. groups and dependencies never overlap.</p>
 */
abstract class AbstractDependencyAwareSortingTest {

    // ------------------------------------------------ provider-lift edge cases - //

    @Test
    void sort_blockedNodeWithAlreadyEmittedProvider_liftsMissingProviderOnly() {
        // Given: a->b and d->b; natural order a,b,c,d — when b is processed, a is already
        // emitted but d is not, so only d is lifted; this covers the seedStack branch where
        // an emitted provider is encountered during transitive-closure computation.
        List<SortableTypeMember> members = staticItems("a", "b", "c", "d");
        Dependencies<SortableTypeMember> dependencies = deps("a", "b", "d", "b");

        // When
        List<SortableTypeMember> result = sort(members, Groups.empty(), dependencies);

        // Then
        List<String> resultNames = names(result);
        assertThat(resultNames).hasSize(4);
        assertThat(resultNames.indexOf("a")).isLessThan(resultNames.indexOf("b"));
        assertThat(resultNames.indexOf("d")).isLessThan(resultNames.indexOf("b"));
    }

    // ------------------------------------------------ scenario 7 --------------- //

    @Test
    void sort_cyclicDependency_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(
                () -> sort(staticItems("a", "b", "c"), Groups.empty(), deps("a", "b", "b", "c", "c", "a")));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class).message().containsIgnoringCase("cycle");
    }

    // ------------------------------------------------ scenario 9 --------------- //

    @Test
    void sort_duplicateMemberNames_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(
                () -> sort(staticItems("apple", "banana", "apple"), Groups.empty(), Dependencies.empty()));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class).hasMessageContaining("apple");
    }

    @Test
    void sort_emptyInput_returnsEmptyList() {
        // When
        List<SortableTypeMember> result = sort(List.of(), Groups.empty(), Dependencies.empty());

        // Then
        assertThat(result).isEmpty();
    }

    // ------------------------------------------------ mixed STATIC/DYNAMIC ----- //

    @Test
    void sort_groupWithMixedNumeration_sortedByDefaultComparator() {
        // Given
        Group<SortableTypeMember> mixed = new Group<>(List.of(
                dynamicMember("beta"), staticMember("charlie"),
                dynamicMember("alpha"), staticMember("delta")));
        List<SortableTypeMember> members = List.of(
                dynamicMember("beta"), staticMember("charlie"),
                dynamicMember("alpha"), staticMember("delta"));

        // When
        List<SortableTypeMember> result = sort(members, new Groups<>(List.of(mixed)), Dependencies.empty());

        // Then
        assertThat(names(result)).containsExactly("charlie", "delta", "alpha", "beta");
    }

    // ------------------------------------------------ empty group -------------- //

    @Test
    void sort_groupWithNoItems_emptyGroupSkippedAndItemsSorted() {
        // Given
        List<SortableTypeMember> members = staticItems("b", "a");
        Groups<SortableTypeMember> emptyGroup = new Groups<>(List.of(new Group<>(List.of())));

        // When
        List<SortableTypeMember> result = sort(members, emptyGroup, Dependencies.empty());

        // Then
        assertThat(names(result)).containsExactly("a", "b");
    }

    // ------------------------------------------------ scenario 8 --------------- //

    @Test
    void sort_memberInTwoGroups_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(() -> sort(
                staticItems("a", "b", "c"),
                grouping(new String[] {"a", "b"}, new String[] {"b", "c"}),
                Dependencies.empty()));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class).hasMessageContaining("b");
    }

    @Test
    void sort_multiProviderTransitiveClosure_allDependencyConstraintsRespected() {
        // Given: b->a, c->a, d->b, d->c, e->c — node a is blocked; its transitive
        // provider closure {b,c,d,e} requires a multi-node topological subset sort,
        // exercising the intra-subset in-degree tracking and nodeSet membership check.
        List<SortableTypeMember> members = staticItems("a", "b", "c", "d", "e");
        Dependencies<SortableTypeMember> dependencies = deps("b", "a", "c", "a", "d", "b", "d", "c", "e", "c");

        // When
        List<SortableTypeMember> result = sort(members, Groups.empty(), dependencies);

        // Then
        List<String> resultNames = names(result);
        assertThat(resultNames).hasSize(5);
        assertThat(resultNames.indexOf("b")).isLessThan(resultNames.indexOf("a"));
        assertThat(resultNames.indexOf("c")).isLessThan(resultNames.indexOf("a"));
        assertThat(resultNames.indexOf("d")).isLessThan(resultNames.indexOf("b"));
        assertThat(resultNames.indexOf("d")).isLessThan(resultNames.indexOf("c"));
        assertThat(resultNames.indexOf("e")).isLessThan(resultNames.indexOf("c"));
    }

    @Test
    void sort_reversedComparatorWithGroup_groupSortedByComparatorInternally() {
        // Given
        Comparator<SortableTypeMember> reversed =
                Comparator.comparing(SortableTypeMember::getName).reversed();

        // When
        List<SortableTypeMember> result = sort(
                staticItems("alpha", "charlie", "beta"),
                grouping(new String[] {"alpha", "charlie", "beta"}),
                Dependencies.empty(),
                reversed);

        // Then
        assertThat(names(result)).containsExactly("charlie", "beta", "alpha");
    }

    // ------------------------------------------------ scenario 13 -------------- //

    @Test
    void sort_reversedComparator_returnsReverseAlphabeticalOrder() {
        // Given
        Comparator<SortableTypeMember> reversed =
                Comparator.comparing(SortableTypeMember::getName).reversed();

        // When
        List<SortableTypeMember> result =
                sort(staticItems("alpha", "beta", "charlie"), Groups.empty(), Dependencies.empty(), reversed);

        // Then
        assertThat(names(result)).containsExactly("charlie", "beta", "alpha");
    }

    // ------------------------------------------------ scenario 11 -------------- //

    @Test
    void sort_sameSeed_producesIdenticalResultsAcrossThreeRuns() {
        // Given
        List<SortableTypeMember> itemList = staticItems("fig", "cherry", "apple", "elderberry", "banana", "date");
        Groups<SortableTypeMember> groups = grouping(new String[] {"fig", "date"});
        Dependencies<SortableTypeMember> dependencies = deps("cherry", "apple", "elderberry", "banana");

        // When
        List<String> first = names(sort(itemList, groups, dependencies));
        List<String> second = names(sort(itemList, groups, dependencies));
        List<String> third = names(sort(itemList, groups, dependencies));

        // Then
        assertThat(second).isEqualTo(first);
        assertThat(third).isEqualTo(first);
    }

    @Test
    void sort_selfDependency_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(() -> sort(staticItems("a", "b"), Groups.empty(), deps("a", "a")));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class).message().containsIgnoringCase("self");
    }

    @Test
    void sort_shuffledInput_producesDeterministicResult() {
        // Given
        List<SortableTypeMember> base = staticItems("fig", "cherry", "apple", "elderberry", "banana", "date");
        Groups<SortableTypeMember> groups = grouping(new String[] {"fig", "date"});
        Dependencies<SortableTypeMember> dependencies = deps("cherry", "apple");
        List<String> expected = names(sort(base, groups, dependencies));
        Random rng = new Random(42);

        for (int run = 0; run < 20; run++) {
            // When
            List<SortableTypeMember> shuffled = new ArrayList<>(base);
            Collections.shuffle(shuffled, rng);
            List<String> actual = names(sort(shuffled, groups, dependencies));

            // Then
            assertThat(actual)
                    .as("run %d: result must be deterministic regardless of input order", run)
                    .isEqualTo(expected);
        }
    }

    @Test
    void sort_singleItem_returnsSameItem() {
        // When
        List<SortableTypeMember> result = sort(staticItems("solo"), Groups.empty(), Dependencies.empty());

        // Then
        assertThat(names(result)).containsExactly("solo");
    }

    // ------------------------------------------------ scenario 12 -------------- //

    @Test
    void sort_twoThousandItems_completesWithinReasonableTime() {
        // Given
        int total = 2000;
        List<SortableTypeMember> bigItems = IntStream.range(0, total)
                .mapToObj(i -> SortableTypeMember.staticMember(String.format("item%04d", i)))
                .collect(Collectors.toList());
        List<Dependencies.Dependency<SortableTypeMember>> depList = IntStream.range(1, 500)
                .mapToObj(i -> new Dependencies.Dependency<>(bigItems.get(i), bigItems.get(i + 500)))
                .toList();
        Dependencies<SortableTypeMember> bigDeps = new Dependencies<>(depList);

        // When
        long start = System.nanoTime();
        List<SortableTypeMember> result = sort(bigItems, Groups.empty(), bigDeps);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        // Then
        assertThat(result).hasSize(total);
        List<String> resultNames = names(result);
        depList.forEach(dep -> assertThat(resultNames.indexOf(dep.getProvider().getName()))
                .as(
                        "%s must precede %s",
                        dep.getProvider().getName(), dep.getDependent().getName())
                .isLessThan(resultNames.indexOf(dep.getDependent().getName())));
        System.out.printf(
                "Large-input test (%d items, %d deps) completed in %d ms%n", total, depList.size(), elapsedMs);
    }

    @Test
    void sort_unknownDependentInDependency_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(() -> sort(staticItems("a", "b"), Groups.empty(), deps("a", "GHOST")));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class);
    }

    @Test
    void sort_unknownMemberInGroup_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(
                () -> sort(staticItems("a", "b"), grouping(new String[] {"a", "NONEXISTENT"}), Dependencies.empty()));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class);
    }

    @Test
    void sort_unknownProviderInDependency_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(() -> sort(staticItems("a", "b"), Groups.empty(), deps("GHOST", "a")));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class);
    }

    @Test
    void sort_validInput_resultIsUnmodifiable() {
        // When
        List<SortableTypeMember> result = sort(staticItems("b", "a"), Groups.empty(), Dependencies.empty());
        Throwable thrown = catchThrowable(() -> result.add(staticMember("x")));

        // Then
        assertThat(thrown).isInstanceOf(UnsupportedOperationException.class);
    }

    // ------------------------------------------------ edge cases --------------- //

    @Test
    void staticMember_blankName_throwsSortingException() {
        // When
        Throwable thrown = catchThrowable(() -> SortableTypeMember.staticMember("   "));

        // Then
        assertThat(thrown).isInstanceOf(SortingException.class).message().containsIgnoringCase("blank");
    }

    /** Creates {@link Dependencies} from alternating provider/dependent name pairs (all STATIC). */
    static Dependencies<SortableTypeMember> deps(String... pairs) {
        SortableTypeMember[] arr = java.util.Arrays.stream(pairs)
                .map(SortableTypeMember::staticMember)
                .toArray(SortableTypeMember[]::new);
        return Dependencies.of(arr);
    }

    static SortableTypeMember dynamicMember(String name) {
        return SortableTypeMember.dynamicMember(name);
    }

    /** Creates a {@link Group} from item names (all STATIC, convenience). */
    static Group<SortableTypeMember> group(String... names) {
        return new Group<>(java.util.Arrays.stream(names)
                .map(SortableTypeMember::staticMember)
                .toList());
    }

    /** Creates a {@link Groups} from vararg name-arrays. */
    @SuppressWarnings("unchecked")
    static Groups<SortableTypeMember> grouping(String[]... groups) {
        return Groups.of(java.util.Arrays.stream(groups)
                .map(groupNames -> group(groupNames))
                .toArray(Group[]::new));
    }

    static List<String> names(List<SortableTypeMember> members) {
        return members.stream().map(SortableTypeMember::getName).toList();
    }

    /** Builds a list of STATIC members from the given names. */
    static List<SortableTypeMember> staticItems(String... names) {
        return java.util.Arrays.stream(names)
                .map(SortableTypeMember::staticMember)
                .toList();
    }

    // --------------------------------------------------------- helpers --------- //

    static SortableTypeMember staticMember(String name) {
        return SortableTypeMember.staticMember(name);
    }

    // --------------------------------------------------------- abstract sort --- //

    abstract List<SortableTypeMember> sort(
            List<SortableTypeMember> members,
            Groups<SortableTypeMember> groups,
            Dependencies<SortableTypeMember> dependencies);

    abstract List<SortableTypeMember> sort(
            List<SortableTypeMember> members,
            Groups<SortableTypeMember> groups,
            Dependencies<SortableTypeMember> dependencies,
            Comparator<SortableTypeMember> comparator);
}
