// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.sorting;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.Value;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Tests the generic sorting API using custom task objects and {@link Integer} items
 * (i.e. types other than {@link SortableTypeMember}) to verify true generalization.
 *
 * <p>{@link SimplifiedDependencyAwareSorter} is exercised.</p>
 */
class GenericSortingTest {

    @Nested
    class CustomTaskTests {
        private static final Comparator<Task> BY_PRIORITY_THEN_ID =
                Comparator.comparingInt(Task::getPriority).thenComparing(Task::getId);

        @Test
        void sort_customTypeWithDependency_depConstraintRespected() {
            // Given
            Task deploy = new Task("deploy", 3);
            Task build = new Task("build", 1);
            Task test = new Task("test", 2);
            Task lint = new Task("lint", 1);

            // When
            List<Task> result = SimplifiedDependencyAwareSorter.sort(
                    List.of(deploy, build, test, lint),
                    Groups.empty(),
                    Dependencies.of(build, test, test, deploy),
                    BY_PRIORITY_THEN_ID);

            // Then
            assertThat(result.indexOf(build)).isLessThan(result.indexOf(test));
            assertThat(result.indexOf(test)).isLessThan(result.indexOf(deploy));
        }

        @Test
        void sort_customTypeWithGroupAndDep_bothConstraintsHonoured() {
            // Given
            Task deploy = new Task("deploy", 3);
            Task build = new Task("build", 1);
            Task test = new Task("test", 2);
            Task lint = new Task("lint", 1);
            Groups<Task> groups = new Groups<>(List.of(Group.of(build, lint)));

            // When
            List<Task> result = SimplifiedDependencyAwareSorter.sort(
                    List.of(deploy, build, test, lint), groups, Dependencies.of(test, deploy), BY_PRIORITY_THEN_ID);

            // Then
            assertThat(result.indexOf(build)).isLessThan(result.indexOf(lint));
            assertThat(Math.abs(result.indexOf(build) - result.indexOf(lint))).isEqualTo(1);
            assertThat(result.indexOf(test)).isLessThan(result.indexOf(deploy));
        }

        @Value
        static class Task {
            String id;
            int priority;
        }
    }

    @Nested
    class IntegerItemTests {
        private static final Comparator<Integer> INT_ORDER = Comparator.naturalOrder();

        @Test
        void sort_fiveHundredIntegerItems_allDepsRespected() {
            // Given
            int total = 500;
            List<Integer> items = IntStream.range(0, total).boxed().collect(Collectors.toList());
            List<Dependencies.Dependency<Integer>> depList = IntStream.range(401, 500)
                    .mapToObj(i -> new Dependencies.Dependency<>(i - 1, i))
                    .toList();

            // When
            List<Integer> result =
                    SimplifiedDependencyAwareSorter.sort(items, Groups.empty(), new Dependencies<>(depList), INT_ORDER);

            // Then
            assertThat(result).hasSize(total);
            depList.forEach(dep -> assertThat(result.indexOf(dep.getProvider()))
                    .as("%d must precede %d", dep.getProvider(), dep.getDependent())
                    .isLessThan(result.indexOf(dep.getDependent())));
        }

        @Test
        void sort_integerDependency_providerBeforeDependent() {
            // When
            List<Integer> result = SimplifiedDependencyAwareSorter.sort(
                    List.of(1, 2, 3), Groups.empty(), Dependencies.of(3, 1), INT_ORDER);

            // Then
            assertThat(result.indexOf(3)).isLessThan(result.indexOf(1));
        }

        @Test
        void sort_integerGroup_membersKeptTogether() {
            // Given
            List<Integer> items = List.of(50, 30, 10, 20, 40);
            Groups<Integer> groups = new Groups<>(List.of(Group.of(50, 30)));

            // When
            List<Integer> result = SimplifiedDependencyAwareSorter.sort(items, groups, Dependencies.empty(), INT_ORDER);

            // Then
            assertThat(result.indexOf(30)).isLessThan(result.indexOf(50));
            assertThat(Math.abs(result.indexOf(30) - result.indexOf(50))).isEqualTo(1);
        }

        @Test
        void sort_integerItems_returnsNaturalOrder() {
            // When
            List<Integer> result = SimplifiedDependencyAwareSorter.sort(
                    List.of(3, 1, 4, 1_000, 5, 9), Groups.empty(), Dependencies.empty(), INT_ORDER);

            // Then
            assertThat(result).containsExactly(1, 3, 4, 5, 9, 1_000);
        }
    }
}
