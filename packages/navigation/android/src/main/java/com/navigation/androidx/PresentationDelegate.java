package com.navigation.androidx;

import static com.navigation.androidx.AwesomeFragment.ARGS_REQUEST_CODE;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public class PresentationDelegate {

    private final AwesomeFragment mFragment;

    private PresentableActivity mPresentableActivity;

    public PresentationDelegate(AwesomeFragment fragment) {
        mFragment = fragment;
    }

    public void setPresentableActivity(PresentableActivity presentableActivity) {
        mPresentableActivity = presentableActivity;
    }

    public void presentFragment(@NonNull final AwesomeFragment presented, final int requestCode, @NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        memoForResult(presented);

        AwesomeFragment parent = mFragment.getParentAwesomeFragment();
        if (parent != null) {
            parent.presentFragment(presented, requestCode, completion, animation);
            return;
        }

        if (mPresentableActivity != null) {
            Bundle args = FragmentHelper.getArguments(presented);
            args.putInt(ARGS_REQUEST_CODE, requestCode);
            presented.setArguments(args);
            mPresentableActivity.presentFragment(presented, completion, animation);
            return;
        }

        completion.run();
    }

    private void memoForResult(AwesomeFragment presented) {
        Bundle args = FragmentHelper.getArguments(presented);
        String presenting = args.getString(PresentableActivity.ARG_PRESENTING_SCENE_ID);
        if (presenting == null) {
            args.putString(PresentableActivity.ARG_PRESENTING_SCENE_ID, mFragment.getSceneId());
            presented.setArguments(args);
        }
    }

    public void dismissFragment(@NonNull Runnable completion, @NonNull TransitionAnimation animation) {
        AwesomeFragment parent = mFragment.getParentAwesomeFragment();
        if (parent != null) {
            parent.dismissFragment(completion, animation);
            return;
        }

        if (mPresentableActivity != null) {
            mPresentableActivity.dismissFragment(mFragment, completion, animation);
            return;
        }

        completion.run();
    }

    @Nullable
    public AwesomeFragment getPresentedFragment() {
        AwesomeFragment parent = mFragment.getParentAwesomeFragment();
        if (parent != null) {
            return parent.getPresentedFragment();
        }

        if (mPresentableActivity != null) {
            return mPresentableActivity.getPresentedFragment(mFragment);
        }

        return null;
    }

    @Nullable
    public AwesomeFragment getPresentingFragment() {
        AwesomeFragment parent = mFragment.getParentAwesomeFragment();
        if (parent != null) {
            return parent.getPresentingFragment();
        }

        if (mPresentableActivity != null) {
            return mPresentableActivity.getPresentingFragment(mFragment);
        }

        return null;
    }

}
