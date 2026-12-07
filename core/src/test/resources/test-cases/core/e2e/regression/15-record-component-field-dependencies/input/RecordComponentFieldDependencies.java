// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.e2e;

class RecordComponentFieldDependencies {
    private record Endpoint(int port) {
        private static final Endpoint TEMPLATE = new Endpoint(5432);
        private static final int DEFAULT_PORT = TEMPLATE.port + 1;
    }

    public static void main(String[] args) {
        if (Endpoint.DEFAULT_PORT != 5433) {
            throw new IllegalStateException("Expected the configured endpoint port");
        }
    }
}
