// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package fixtures;

class NestedOrderingTest {

    class Bookkeeping {}

    static void buildFixture() {}

    @AfterAll
    static void closeStore() {}

    @AfterEach
    void tearDown() {}

    @Nested
    class UncachedReads {

        @Test
        void read_existing_returnsValue() {}
    }

    void resetFixture() {}

    @AfterAll
    static void closeCache() {}

    @BeforeEach
    void setUp() {}

    @Test
    void read_existing_returnsValue() {}

    @Nested
    class CachedReads {

        static void buildFixture() {}

        @AfterAll
        static void closePool() {}

        @AfterEach
        void tearDown() {}

        @Nested
        class CachedValues {

            @AfterEach
            void tearDown() {}

            @Nested
            class MissingValues {

                @AfterEach
                void tearDown() {}

                @Test
                void read_missing_usesFallback() {}
            }

            @Test
            void read_existing_returnsValue() {}
        }

        @Test
        void read_existing_returnsValue() {}

        @BeforeEach
        void setUp() {}

        @BeforeAll
        static void openPool() {}
    }

    @BeforeAll
    static void openStore() {}

    @AfterEach
    void releaseReader() {}

    @Test
    void read_empty_returnsDefault() {}

    @BeforeEach
    void clearCache() {}

    @BeforeAll
    static void openCache() {}
}

@interface AfterAll {}

@interface AfterEach {}

@interface BeforeAll {}

@interface BeforeEach {}

@interface Nested {}

@interface Test {}
