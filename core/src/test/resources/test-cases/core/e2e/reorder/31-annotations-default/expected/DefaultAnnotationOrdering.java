// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0

@Zx
@Bee
@LongerName
@Short("abcdefghijklmnopqrstuvwxyz")
class DefaultAnnotationOrdering {}

@interface Zx {}

@interface Bee {}

@interface Short {
    String value();
}

@interface LongerName {}
