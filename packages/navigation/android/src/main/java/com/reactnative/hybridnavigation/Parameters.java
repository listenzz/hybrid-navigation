package com.reactnative.hybridnavigation;

import android.os.Bundle;
import android.os.Parcelable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.facebook.react.bridge.ReadableArray;
import com.facebook.react.bridge.ReadableMap;
import com.facebook.react.bridge.ReadableMapKeySetIterator;
import com.facebook.react.bridge.ReadableType;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@SuppressWarnings({"rawtypes", "unchecked"})
public class Parameters {

    @NonNull
    static Bundle mergeOptions(@NonNull Bundle target, @Nullable Bundle source) {
        if (source == null) {
            return target;
        }
        Bundle merged = new Bundle(target);
        for (String key : source.keySet()) {
            Object srcVal = source.get(key);
            if (srcVal == null) {
                merged.putString(key, null);
            } else if (srcVal instanceof Bundle srcBundle) {
                Object targetVal = merged.get(key);
                if (targetVal instanceof Bundle targetBundle) {
                    merged.putBundle(key, mergeOptions(targetBundle, srcBundle));
                } else {
                    merged.putBundle(key, new Bundle(srcBundle));
                }
            } else if (srcVal instanceof List<?> srcList) {
                Object targetVal = merged.get(key);
                if (targetVal instanceof List<?> targetList) {
                    merged.putSerializable(key, mergeLists(targetList, srcList));
                } else {
                    merged.putSerializable(key, new ArrayList<>(srcList));
                }
            } else {
                putBundleValue(merged, key, srcVal);
            }
        }
        return merged;
    }

    @NonNull
    private static ArrayList<?> mergeLists(@NonNull List<?> target, @NonNull List<?> source) {
        if (target.size() != source.size()) {
            return new ArrayList<>(source);
        }
        for (int i = 0; i < source.size(); i++) {
            if (!(target.get(i) instanceof Bundle) || !(source.get(i) instanceof Bundle)) {
                return new ArrayList<>(source);
            }
        }
        ArrayList<Bundle> result = new ArrayList<>(source.size());
        for (int i = 0; i < source.size(); i++) {
            result.add(mergeOptions((Bundle) target.get(i), (Bundle) source.get(i)));
        }
        return result;
    }

    private static void putBundleValue(@NonNull Bundle out, @NonNull String key, @NonNull Object value) {
        if (value instanceof Boolean v) {
            out.putBoolean(key, v);
        } else if (value instanceof Integer v) {
            out.putInt(key, v);
        } else if (value instanceof Long v) {
            out.putLong(key, v);
        } else if (value instanceof Double v) {
            out.putDouble(key, v);
        } else if (value instanceof Float v) {
            out.putFloat(key, v);
        } else if (value instanceof String v) {
            out.putString(key, v);
        } else if (value instanceof Parcelable v) {
            out.putParcelable(key, v);
        } else if (value instanceof Serializable v) {
            out.putSerializable(key, v);
        } else {
            throw new IllegalArgumentException("Could not merge value of type " + value.getClass() + " for key: " + key);
        }
    }

    @NonNull
    public static Bundle toBundle(@NonNull ReadableMap readableMap) {
        ReadableMapKeySetIterator iterator = readableMap.keySetIterator();

        Bundle bundle = new Bundle();
        while (iterator.hasNextKey()) {
            String key = iterator.nextKey();
            ReadableType readableType = readableMap.getType(key);
            switch (readableType) {
                case Null:
                    bundle.putString(key, null);
                    break;
                case Boolean:
                    bundle.putBoolean(key, readableMap.getBoolean(key));
                    break;
                case Number:
                    // Can be int or double.
                    bundle.putDouble(key, readableMap.getDouble(key));
                    break;
                case String:
                    bundle.putString(key, readableMap.getString(key));
                    break;
                case Map:
                    bundle.putBundle(key, toBundle(Objects.requireNonNull(readableMap.getMap(key))));
                    break;
                case Array:
                    bundle.putSerializable(key, toList(Objects.requireNonNull(readableMap.getArray(key))));
                    break;
                default:
                    throw new IllegalArgumentException("Could not convert object with key: " + key + ".");
            }
        }

        return bundle;
    }

    @NonNull
    public static ArrayList toList(@NonNull ReadableArray readableArray) {
        ArrayList list = new ArrayList();

        for (int i = 0; i < readableArray.size(); i++) {
            switch (readableArray.getType(i)) {
                case Null:
                    list.add(null);
                    break;
                case Boolean:
                    list.add(readableArray.getBoolean(i));
                    break;
                case Number:
                    double number = readableArray.getDouble(i);
                    if (Double.isFinite(number)
                            && number == Math.rint(number)
                            && number >= Integer.MIN_VALUE
                            && number <= Integer.MAX_VALUE) {
                        // Add as an integer
                        list.add((int) number);
                    } else {
                        // Add as a double
                        list.add(number);
                    }
                    break;
                case String:
                    list.add(readableArray.getString(i));
                    break;
                case Map:
                    list.add(toBundle(readableArray.getMap(i)));
                    break;
                case Array:
                    list.add(toList(readableArray.getArray(i)));
                    break;
                default:
                    throw new IllegalArgumentException("Could not convert object in array.");
            }
        }

        return list;
    }
}
