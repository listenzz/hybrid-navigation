package com.navigation.androidx;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.animation.Animation;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.FragmentTransaction;

public class StackDelegate {

    private final AwesomeFragment mFragment;
    @Nullable
    private ValueAnimator mScrimAnimator;

    public StackDelegate(AwesomeFragment fragment) {
        mFragment = fragment;
    }

    public Window getWindow() {
        return mFragment.getWindow();
    }

    private View requireView() {
        return mFragment.requireView();
    }

    private Style getStyle() {
        return mFragment.mStyle;
    }

    private Context requireContext() {
        return mFragment.requireContext();
    }

    public LayoutInflater onGetLayoutInflater(LayoutInflater layoutInflater, @Nullable Bundle savedInstanceState) {
        return new StackLayoutInflater(requireContext(), layoutInflater);
    }

    public boolean isStackRoot() {
        StackFragment stackFragment = mFragment.getStackFragment();
        if (stackFragment == null) {
            return false;
        }
        AwesomeFragment root = stackFragment.getRootFragment();
        if (root == null) {
            return false;
        }
        AwesomeFragment current = mFragment;
        while (current != null) {
            if (current == root) {
                return true;
            }
            if (current == stackFragment) {
                break;
            }
            current = current.getParentAwesomeFragment();
        }
        return false;
    }

    public boolean hasStackParent() {
        AwesomeFragment parent = mFragment.getParentAwesomeFragment();
        return (parent instanceof StackFragment);
    }

    void cancelScrim() {
        if (mScrimAnimator != null) {
            mScrimAnimator.cancel();
            mScrimAnimator = null;
        }
    }

    void drawScrimIfNeeded(int transit, boolean enter, @Nullable Animation anim) {
        if (!hasStackParent() || anim == null || anim.getDuration() <= 0) {
            return;
        }
        if (mFragment.getView() == null) {
            return;
        }
        StackFragment stackFragment = mFragment.getStackFragment();
        if (stackFragment == null || stackFragment.getView() == null) {
            return;
        }

        TransitionAnimation animation = mFragment.getAnimation();
        if (animation == TransitionAnimation.None) {
            return;
        }
        if (animation.exit == animation.popEnter) {
            if (transit == FragmentTransaction.TRANSIT_FRAGMENT_CLOSE && !enter) {
                ViewCompat.setTranslationZ(requireView(), -1f);
                drawScrim(stackFragment, anim.getDuration(), true);
            }
        } else {
            if (transit == FragmentTransaction.TRANSIT_FRAGMENT_OPEN && !enter) {
                drawScrim(stackFragment, anim.getDuration(), true);
            } else if (transit == FragmentTransaction.TRANSIT_FRAGMENT_CLOSE && enter) {
                drawScrim(stackFragment, anim.getDuration(), false);
            }
        }
    }

    private void drawScrim(@NonNull StackFragment stackFragment, long duration, boolean open) {
        cancelScrim();
        View stackView = stackFragment.getView();
        View root = mFragment.getView();
        Style style = getStyle();
        if (stackView == null || root == null || style == null) {
            return;
        }
        int vWidth = stackView.getWidth();
        int vHeight = stackView.getHeight();

        ColorDrawable colorDrawable = new ColorDrawable(0x00000000);
        colorDrawable.setBounds(0, 0, vWidth, vHeight);

        root.setForeground(colorDrawable);
        int scrimAlpha = style.getScrimAlpha();
        ValueAnimator valueAnimator = open ? ValueAnimator.ofInt(0, scrimAlpha) : ValueAnimator.ofInt(scrimAlpha, 0);
        mScrimAnimator = valueAnimator;
        valueAnimator.setDuration(duration);
        valueAnimator.addUpdateListener(animation -> {
            int value = (Integer) animation.getAnimatedValue();
            colorDrawable.setColor(value << 24);
        });
        valueAnimator.addListener(new AnimatorListenerAdapter() {
            private void clearScrim() {
                if (mScrimAnimator == valueAnimator) {
                    mScrimAnimator = null;
                }
                if (root.getForeground() == colorDrawable) {
                    root.setForeground(null);
                }
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                clearScrim();
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                clearScrim();
            }
        });
        valueAnimator.start();
    }
}
