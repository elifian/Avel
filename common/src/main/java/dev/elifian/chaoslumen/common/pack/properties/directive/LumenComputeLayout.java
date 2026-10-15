package dev.elifian.chaoslumen.common.pack.properties.directive;

import dev.elifian.chaoslumen.common.pack.load.preprocess.LumenTextCursor;
import dev.elifian.chaoslumen.common.pack.properties.macro.LumenLiterals;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

record LumenComputeLayout(int[] workGroups, float[] workGroupsRender, int[] localSize) {
    private static final String WORK_GROUPS_CONSTANT = "workGroups";
    private static final String WORK_GROUPS_RENDER_CONSTANT = "workGroupsRender";
    private static final int WORK_GROUP_AXES = 3;
    private static final int RENDER_SCALE_AXES = 2;
    private static final float FULL_RENDER_SCALE = 1.0F;
    private static final int DEFAULT_LOCAL_SIZE = 1;
    private static final String[] LOCAL_SIZE_AXES = { "local_size_x", "local_size_y", "local_size_z" };
    private static final char ASSIGNMENT = '=';
    private static final char ARGUMENTS_OPEN = '(';
    private static final String ARGUMENTS_CLOSE = ")";
    private static final String ARGUMENT_SEPARATOR = ",";

    static LumenComputeLayout parse(String computeSource) {
        Map<String, String> constants = new HashMap<>();
        LumenConstDeclarations.collect(computeSource, constants);
        int[] workGroups = parseWorkGroups(constants);
        float[] workGroupsRender = workGroups == null ? parseWorkGroupsRender(constants) : null;
        return new LumenComputeLayout(workGroups, workGroupsRender, parseLocalSize(computeSource));
    }

    private static int[] parseWorkGroups(Map<String, String> constants) {
        String[] components = vectorComponents(constants.get(WORK_GROUPS_CONSTANT), WORK_GROUP_AXES);
        return components == null ? null : parseIntegers(components);
    }

    private static float[] parseWorkGroupsRender(Map<String, String> constants) {
        String[] components = vectorComponents(constants.get(WORK_GROUPS_RENDER_CONSTANT), RENDER_SCALE_AXES);
        float[] renderScale = components == null ? null : parseFloats(components);
        return renderScale == null ? fullRenderScale() : renderScale;
    }

    private static float[] fullRenderScale() {
        return new float[] { FULL_RENDER_SCALE, FULL_RENDER_SCALE };
    }

    private static int[] parseLocalSize(String computeSource) {
        int[] localSize = null;
        for (int axis = 0; axis < LOCAL_SIZE_AXES.length; axis++) {
            String declaredSize = readDeclaredAxisSize(computeSource, LOCAL_SIZE_AXES[axis]);
            if (declaredSize == null) {
                continue;
            }
            if (localSize == null) {
                localSize = defaultLocalSize();
            }
            localSize[axis] = Integer.parseInt(declaredSize);
        }
        return localSize;
    }

    private static String readDeclaredAxisSize(String computeSource, String axisName) {
        int axisStart = computeSource.indexOf(axisName);
        if (axisStart < 0) {
            return null;
        }
        LumenTextCursor cursor = new LumenTextCursor(computeSource, axisStart + axisName.length());
        cursor.skipSpaces();
        if (!cursor.consume(ASSIGNMENT)) {
            return null;
        }
        cursor.skipSpaces();
        int digitsStart = cursor.position();
        while (!cursor.isAtEnd() && Character.isDigit(cursor.current())) {
            cursor.advance();
        }
        String digits = cursor.textSince(digitsStart);
        return digits.isEmpty() ? null : digits;
    }

    private static int[] defaultLocalSize() {
        int[] localSize = new int[LOCAL_SIZE_AXES.length];
        Arrays.fill(localSize, DEFAULT_LOCAL_SIZE);
        return localSize;
    }

    private static String[] vectorComponents(String value, int componentCount) {
        if (value == null) {
            return null;
        }
        int open = value.indexOf(ARGUMENTS_OPEN);
        if (open < 0 || !value.endsWith(ARGUMENTS_CLOSE)) {
            return null;
        }
        String[] arguments = value.substring(open + 1, value.length() - ARGUMENTS_CLOSE.length())
                .split(ARGUMENT_SEPARATOR);
        for (int i = 0; i < arguments.length; i++) {
            arguments[i] = arguments[i].trim();
        }
        if (arguments.length == 1) {
            return repeated(arguments[0], componentCount);
        }
        return arguments.length == componentCount ? arguments : null;
    }

    private static String[] repeated(String component, int componentCount) {
        String[] components = new String[componentCount];
        Arrays.fill(components, component);
        return components;
    }

    private static int[] parseIntegers(String[] components) {
        int[] values = new int[components.length];
        try {
            for (int i = 0; i < components.length; i++) {
                values[i] = Integer.parseInt(components[i]);
            }
        } catch (NumberFormatException exception) {
            return null;
        }
        return values;
    }

    private static float[] parseFloats(String[] components) {
        float[] values = new float[components.length];
        try {
            for (int i = 0; i < components.length; i++) {
                values[i] = LumenLiterals.parseGlslFloat(components[i]);
            }
        } catch (NumberFormatException exception) {
            return null;
        }
        return values;
    }
}
