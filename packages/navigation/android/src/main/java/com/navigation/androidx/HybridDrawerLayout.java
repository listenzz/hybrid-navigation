package com.navigation.androidx;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.window.BackEvent;
import android.window.OnBackAnimationCallback;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.activity.ComponentActivity;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GravityCompat;
import androidx.customview.widget.ViewDragHelper;

import com.facebook.react.uimanager.RootView;
import com.facebook.react.uimanager.events.NativeGestureUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class HybridDrawerLayout extends ViewGroup {

    public static final int STATE_IDLE = 0;
    public static final int STATE_DRAGGING = 1;
    public static final int STATE_SETTLING = 2;

    public static final int LOCK_MODE_UNLOCKED = 0;
    public static final int LOCK_MODE_LOCKED_CLOSED = 1;
    public static final int LOCK_MODE_LOCKED_OPEN = 2;

    public interface DrawerListener {
        void onDrawerSlide(@NonNull View drawerView, float slideOffset);
        void onDrawerOpened(@NonNull View drawerView);
        void onDrawerClosed(@NonNull View drawerView);
        void onDrawerStateChanged(int newState);
    }

    public static abstract class SimpleDrawerListener implements DrawerListener {
        @Override
        public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {
        }

        @Override
        public void onDrawerOpened(@NonNull View drawerView) {
        }

        @Override
        public void onDrawerClosed(@NonNull View drawerView) {
        }

        @Override
        public void onDrawerStateChanged(int newState) {
        }
    }

    public static class LayoutParams extends MarginLayoutParams {
        private static final int[] LAYOUT_ATTRS = new int[]{android.R.attr.layout_gravity};
        public int gravity = Gravity.NO_GRAVITY;

        public LayoutParams(@NonNull Context context, @Nullable AttributeSet attrs) {
            super(context, attrs);
            TypedArray typedArray = context.obtainStyledAttributes(attrs, LAYOUT_ATTRS);
            try {
                gravity = typedArray.getInt(0, Gravity.NO_GRAVITY);
            } finally {
                typedArray.recycle();
            }
        }

        public LayoutParams(int width, int height) {
            super(width, height);
        }

        public LayoutParams(int width, int height, int gravity) {
            super(width, height);
            this.gravity = gravity;
        }

        public LayoutParams(@NonNull LayoutParams source) {
            super(source);
            this.gravity = source.gravity;
        }

        public LayoutParams(@NonNull MarginLayoutParams source) {
            super(source);
        }

        public LayoutParams(@NonNull ViewGroup.LayoutParams source) {
            super(source);
        }
    }

    private static final int DRAG_NONE = 0;
    private static final int DRAG_OPEN = 1;
    private static final int DRAG_CLOSE = 2;
    private static final int SYSTEM_GESTURE_EXCLUSION_WIDTH_DP = 200;
    private static final int OPEN_EDGE_WIDTH_DP = SYSTEM_GESTURE_EXCLUSION_WIDTH_DP;
    private static final int OPEN_GESTURE_ACTIVATION_DISTANCE_DP = 24;
    private static final int SETTLE_VELOCITY_DP = 350;
    private static final float HORIZONTAL_ACTIVATION_RATIO = 1.2f;
    private static final float OPEN_SETTLE_THRESHOLD = 0.22f;
    private static final float CLOSE_SETTLE_THRESHOLD = 0.78f;
    private static final float DRAWER_CLOSED_EPSILON = 0.01f;
    private static final float DRAWER_OPEN_EPSILON = 0.99f;

    private final int openEdgeWidth;
    private final int systemGestureExclusionWidth;
    private final int openGestureTriggerDistance;
    private final int settleVelocity;
    private final int touchSlop;
    private final ViewDragHelper dragHelper;
    private final Paint scrimPaint = new Paint();
    private final List<DrawerListener> listeners = new CopyOnWriteArrayList<>();

    private int scrimColor = Color.TRANSPARENT;
    private float drawerElevation = 0f;
    private int lockMode = LOCK_MODE_UNLOCKED;
    private int drawerState = STATE_IDLE;
    private float drawerProgress = 0f;
    private boolean drawerOpened = false;
    private boolean pendingOpenNotify = false;
    private boolean pendingCloseNotify = false;

    private float downX;
    private float downY;
    private float dragStartProgress;
    private boolean closeDragCandidate;
    private boolean openDragCandidate;
    private boolean tapOutsideDrawerCandidate;
    private boolean openGestureEnabled;
    private boolean nativeGestureStarted;
    private int activeDragMode = DRAG_NONE;
    private View activeDrawerChild;
    private View activeNativeGestureView;
    private VelocityTracker velocityTracker;

    private OnBackInvokedCallback backGestureCallback;
    private boolean backGestureCallbackRegistered;
    private boolean backGestureActive;

    public HybridDrawerLayout(@NonNull Context context) {
        this(context, null);
    }

    public HybridDrawerLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HybridDrawerLayout(@NonNull Context context, @Nullable AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
        float density = getResources().getDisplayMetrics().density;
        openEdgeWidth = Math.round(OPEN_EDGE_WIDTH_DP * density);
        systemGestureExclusionWidth = Math.round(SYSTEM_GESTURE_EXCLUSION_WIDTH_DP * density);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        openGestureTriggerDistance = Math.max(touchSlop * 2, Math.round(OPEN_GESTURE_ACTIVATION_DISTANCE_DP * density));
        settleVelocity = Math.round(SETTLE_VELOCITY_DP * density);
        dragHelper = ViewDragHelper.create(this, 1.0f, new ViewDragHelper.Callback() {
            @Override
            public boolean tryCaptureView(@NonNull View child, int pointerId) {
                return isDrawerChild(child);
            }

            @Override
            public int getViewHorizontalDragRange(@NonNull View child) {
                return isDrawerChild(child) ? child.getWidth() : 0;
            }

            @Override
            public int clampViewPositionHorizontal(@NonNull View child, int left, int dx) {
                int width = child.getWidth();
                if (isStartDrawerOnLeft(child)) {
                    return Math.max(-width, Math.min(0, left));
                }
                int parentWidth = getWidth();
                return Math.max(parentWidth - width, Math.min(parentWidth, left));
            }

            @Override
            public int clampViewPositionVertical(@NonNull View child, int top, int dy) {
                return child.getTop();
            }

            @Override
            public void onViewPositionChanged(@NonNull View changedView, int left, int top, int dx, int dy) {
                int drawerWidth = changedView.getWidth();
                if (drawerWidth <= 0) {
                    return;
                }
                float progress;
                if (isStartDrawerOnLeft(changedView)) {
                    progress = (left + drawerWidth) / (float) drawerWidth;
                } else {
                    progress = (getWidth() - left) / (float) drawerWidth;
                }
                updateDrawerProgressInternal(changedView, progress);
            }

            @Override
            public void onViewDragStateChanged(int state) {
                if (activeDragMode != DRAG_NONE || backGestureActive) {
                    return;
                }
                int mappedState = switch (state) {
                    case ViewDragHelper.STATE_DRAGGING -> STATE_DRAGGING;
                    case ViewDragHelper.STATE_SETTLING -> STATE_SETTLING;
                    default -> STATE_IDLE;
                };
                setDrawerState(mappedState);
                if (mappedState == STATE_IDLE) {
                    finalizeDrawerSettle();
                }
            }
        });
    }

    public void addDrawerListener(@NonNull DrawerListener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeDrawerListener(@NonNull DrawerListener listener) {
        listeners.remove(listener);
    }

    public void setScrimColor(int color) {
        scrimColor = color;
        invalidate();
    }

    public void setDrawerElevation(float elevation) {
        drawerElevation = elevation;
        View drawer = findDrawerChild();
        if (drawer != null) {
            drawer.setElevation(elevation);
        }
    }

    public void setDrawerLockMode(int lockMode, int edgeGravity) {
        this.lockMode = lockMode;
        if (lockMode == LOCK_MODE_LOCKED_CLOSED && isDrawerVisible(edgeGravity)) {
            closeDrawer(edgeGravity);
        } else if (lockMode == LOCK_MODE_LOCKED_OPEN && !isDrawerOpen(edgeGravity)) {
            openDrawer(edgeGravity);
        }
    }

    public void setOpenGestureEnabled(boolean enabled) {
        openGestureEnabled = enabled;
        updateSystemGestureExclusionRect();
        updateBackGestureCallback();
    }

    public boolean isDrawerOpen(int drawerGravity) {
        return pendingOpenNotify || (!pendingCloseNotify && (drawerOpened || drawerProgress >= DRAWER_OPEN_EPSILON));
    }

    public boolean isDrawerVisible(int drawerGravity) {
        return drawerProgress > DRAWER_CLOSED_EPSILON;
    }

    public void openDrawer(int gravity) {
        View drawerChild = findDrawerChild();
        if (drawerChild == null) {
            return;
        }

        if (!isLaidOut() || drawerChild.getWidth() <= 0) {
            drawerProgress = 1f;
            pendingOpenNotify = true;
            pendingCloseNotify = false;
            drawerChild.setVisibility(VISIBLE);
            requestLayout();
            return;
        }

        drawerChild.setVisibility(VISIBLE);
        int targetLeft = computeDrawerLeft(drawerChild, 1f);
        if (drawerChild.getLeft() == targetLeft && drawerProgress >= DRAWER_OPEN_EPSILON) {
            updateDrawerProgressInternal(drawerChild, 1f);
            dispatchDrawerOpened(drawerChild);
            return;
        }

        setDrawerState(STATE_SETTLING);
        if (dragHelper.smoothSlideViewTo(drawerChild, targetLeft, drawerChild.getTop())) {
            postInvalidateOnAnimation();
        } else {
            positionDrawerToProgress(drawerChild, 1f);
            setDrawerState(STATE_IDLE);
            dispatchDrawerOpened(drawerChild);
        }
    }

    public void closeDrawer(int gravity) {
        View drawerChild = findDrawerChild();
        if (drawerChild == null) {
            return;
        }

        if (!isLaidOut() || drawerChild.getWidth() <= 0) {
            drawerProgress = 0f;
            pendingCloseNotify = drawerOpened;
            pendingOpenNotify = false;
            drawerChild.setVisibility(INVISIBLE);
            requestLayout();
            return;
        }

        int targetLeft = computeDrawerLeft(drawerChild, 0f);
        if (drawerChild.getLeft() == targetLeft && drawerProgress <= DRAWER_CLOSED_EPSILON) {
            updateDrawerProgressInternal(drawerChild, 0f);
            drawerChild.setVisibility(INVISIBLE);
            dispatchDrawerClosed(drawerChild);
            return;
        }

        setDrawerState(STATE_SETTLING);
        if (dragHelper.smoothSlideViewTo(drawerChild, targetLeft, drawerChild.getTop())) {
            postInvalidateOnAnimation();
        } else {
            positionDrawerToProgress(drawerChild, 0f);
            drawerChild.setVisibility(INVISIBLE);
            setDrawerState(STATE_IDLE);
            dispatchDrawerClosed(drawerChild);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(widthSize, heightSize);

        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }

            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            if (isDrawerChild(child)) {
                int horizontalMargins = lp.leftMargin + lp.rightMargin;
                int verticalMargins = lp.topMargin + lp.bottomMargin;
                int drawerWidthSpec = getChildMeasureSpec(widthMeasureSpec, Math.max(0, horizontalMargins), lp.width);
                int drawerHeightSpec = getChildMeasureSpec(heightMeasureSpec, Math.max(0, verticalMargins), lp.height);
                child.measure(drawerWidthSpec, drawerHeightSpec);
                child.setElevation(drawerElevation);
            } else {
                int contentWidthSpec = MeasureSpec.makeMeasureSpec(
                        Math.max(0, widthSize - lp.leftMargin - lp.rightMargin),
                        MeasureSpec.EXACTLY
                );
                int contentHeightSpec = MeasureSpec.makeMeasureSpec(
                        Math.max(0, heightSize - lp.topMargin - lp.bottomMargin),
                        MeasureSpec.EXACTLY
                );
                child.measure(contentWidthSpec, contentHeightSpec);
            }
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        int count = getChildCount();

        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) {
                continue;
            }

            LayoutParams lp = (LayoutParams) child.getLayoutParams();
            if (isDrawerChild(child)) {
                int childWidth = child.getMeasuredWidth();
                int childHeight = child.getMeasuredHeight();
                int childLeft = computeDrawerLeft(child, drawerProgress, width, childWidth);
                int childTop = lp.topMargin;
                child.layout(childLeft, childTop, childLeft + childWidth, childTop + Math.min(height, childHeight));
                child.setVisibility(drawerProgress > 0f ? VISIBLE : INVISIBLE);
            } else {
                child.layout(
                        lp.leftMargin,
                        lp.topMargin,
                        lp.leftMargin + child.getMeasuredWidth(),
                        lp.topMargin + child.getMeasuredHeight()
                );
            }
        }

        View drawerChild = findDrawerChild();
        if (drawerChild != null) {
            if (pendingOpenNotify) {
                pendingOpenNotify = false;
                dispatchDrawerSlide(drawerChild, 1f);
                dispatchDrawerOpened(drawerChild);
            } else if (pendingCloseNotify) {
                pendingCloseNotify = false;
                dispatchDrawerSlide(drawerChild, 0f);
                dispatchDrawerClosed(drawerChild);
            }
        }
    }

    @Override
    protected boolean drawChild(@NonNull Canvas canvas, @NonNull View child, long drawingTime) {
        boolean result = super.drawChild(canvas, child, drawingTime);
        if (scrimColor != Color.TRANSPARENT && !isDrawerChild(child) && drawerProgress > 0f) {
            int baseAlpha = (scrimColor & 0xff000000) >>> 24;
            int alpha = (int) (baseAlpha * drawerProgress);
            int color = (alpha << 24) | (scrimColor & 0x00ffffff);
            scrimPaint.setColor(color);
            canvas.drawRect(0, 0, getWidth(), getHeight(), scrimPaint);
        }
        return result;
    }

    @Override
    public void computeScroll() {
        if (dragHelper.continueSettling(true)) {
            postInvalidateOnAnimation();
        }
    }

    @Override
    public void requestDisallowInterceptTouchEvent(boolean disallowIntercept) {
        if (disallowIntercept && (openDragCandidate || activeDragMode != DRAG_NONE)) {
            super.requestDisallowInterceptTouchEvent(false);
            return;
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateSystemGestureExclusionRect();
        updateBackGestureCallback();
    }

    @Override
    protected void onDetachedFromWindow() {
        unregisterBackGestureCallback();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateSystemGestureExclusionRect();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            beginTouchTracking(event);
        } else if (velocityTracker != null) {
            velocityTracker.addMovement(event);
        }

        if (activeDragMode != DRAG_NONE) {
            return handleActiveDrawerDrag(event);
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (tryStartDrawerDrag(event)) {
                return handleActiveDrawerDrag(event);
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (tapOutsideDrawerCandidate && action == MotionEvent.ACTION_UP && isDrawerVisible(GravityCompat.START)) {
                float dx = Math.abs(event.getX() - downX);
                float dy = Math.abs(event.getY() - downY);
                if (dx <= touchSlop && dy <= touchSlop && lockMode != LOCK_MODE_LOCKED_OPEN) {
                    closeDrawer(GravityCompat.START);
                    resetTouchTracking();
                    return true;
                }
            }
            resetTouchTracking();
        }

        return super.dispatchTouchEvent(event);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (activeDragMode != DRAG_NONE || tapOutsideDrawerCandidate) {
            return true;
        }

        int action = event.getActionMasked();
        if (!isDrawerVisible(GravityCompat.START)) {
            if (!openGestureEnabled || !openDragCandidate) {
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE && isVerticalGesture(event)) {
                openDragCandidate = false;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                openDragCandidate = false;
            }
            return false;
        }

        return false;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return activeDragMode != DRAG_NONE || tapOutsideDrawerCandidate;
    }

    @Override
    protected ViewGroup.LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
    }

    @Override
    protected ViewGroup.LayoutParams generateLayoutParams(ViewGroup.LayoutParams p) {
        if (p instanceof LayoutParams lp) {
            return new LayoutParams(lp);
        }
        if (p instanceof MarginLayoutParams mlp) {
            return new LayoutParams(mlp);
        }
        return new LayoutParams(p);
    }

    @Override
    protected boolean checkLayoutParams(ViewGroup.LayoutParams p) {
        return p instanceof LayoutParams && super.checkLayoutParams(p);
    }

    @Override
    public ViewGroup.LayoutParams generateLayoutParams(AttributeSet attrs) {
        return new LayoutParams(getContext(), attrs);
    }

    private void updateBackGestureCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return;
        }

        if (!openGestureEnabled || !isAttachedToWindow()) {
            unregisterBackGestureCallback();
            return;
        }

        if (backGestureCallbackRegistered) {
            return;
        }

        Activity activity = findActivity();
        if (activity == null) {
            return;
        }

        backGestureCallback = createBackGestureCallback();
        activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                backGestureCallback
        );
        backGestureCallbackRegistered = true;
    }

    private void unregisterBackGestureCallback() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !backGestureCallbackRegistered) {
            return;
        }

        Activity activity = findActivity();
        if (activity != null && backGestureCallback != null) {
            activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backGestureCallback);
        }
        backGestureCallbackRegistered = false;
        backGestureCallback = null;
        backGestureActive = false;
    }

    private OnBackAnimationCallback createBackGestureCallback() {
        return new OnBackAnimationCallback() {
            @Override
            public void onBackStarted(@NonNull BackEvent backEvent) {
                beginBackGesture(backEvent);
            }

            @Override
            public void onBackProgressed(@NonNull BackEvent backEvent) {
                progressBackGesture(backEvent);
            }

            @Override
            public void onBackCancelled() {
                cancelBackGesture();
            }

            @Override
            public void onBackInvoked() {
                finishBackGesture();
            }
        };
    }

    private void beginBackGesture(BackEvent backEvent) {
        backGestureActive = openGestureEnabled
                && lockMode != LOCK_MODE_LOCKED_CLOSED
                && backEvent.getSwipeEdge() == BackEvent.EDGE_LEFT
                && isDrawerClosed();

        if (backGestureActive) {
            activeDrawerChild = findDrawerChild();
            if (activeDrawerChild == null || activeDrawerChild.getWidth() <= 0) {
                backGestureActive = false;
                return;
            }
            dragHelper.abort();
            setDrawerState(STATE_DRAGGING);
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            positionDrawerToProgress(activeDrawerChild, 0f);
        }
    }

    private void progressBackGesture(BackEvent backEvent) {
        if (!backGestureActive || activeDrawerChild == null) {
            return;
        }
        positionDrawerToProgress(activeDrawerChild, backEvent.getProgress());
    }

    private void cancelBackGesture() {
        if (backGestureActive) {
            backGestureActive = false;
            activeDrawerChild = null;
            closeDrawer(GravityCompat.START);
            return;
        }
        backGestureActive = false;
        activeDrawerChild = null;
    }

    private void finishBackGesture() {
        if (!backGestureActive) {
            invokeFallbackBack();
            return;
        }

        backGestureActive = false;
        activeDrawerChild = null;
        openDrawer(GravityCompat.START);
    }

    private void invokeFallbackBack() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            unregisterBackGestureCallback();
        }

        Activity activity = findActivity();
        if (activity instanceof ComponentActivity componentActivity) {
            componentActivity.getOnBackPressedDispatcher().onBackPressed();
        }

        post(this::updateBackGestureCallback);
    }

    private void updateSystemGestureExclusionRect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (openGestureEnabled) {
                int width = getWidth() == 0 ? systemGestureExclusionWidth : Math.min(systemGestureExclusionWidth, getWidth());
                setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, width, getHeight())));
            } else {
                setSystemGestureExclusionRects(new ArrayList<>());
            }
        }
    }

    private void beginTouchTracking(MotionEvent event) {
        downX = event.getX();
        downY = event.getY();
        dragStartProgress = 0f;
        activeDragMode = DRAG_NONE;
        activeDrawerChild = findDrawerChild();
        float currentProgress = drawerProgress;
        boolean drawerVisible = currentProgress > DRAWER_CLOSED_EPSILON;
        closeDragCandidate = drawerVisible && lockMode != LOCK_MODE_LOCKED_OPEN;
        openDragCandidate = openGestureEnabled
                && lockMode != LOCK_MODE_LOCKED_CLOSED
                && !drawerVisible
                && isInsideOpenEdge(activeDrawerChild, downX);
        tapOutsideDrawerCandidate = drawerVisible && isPointOutsideOpenDrawer(activeDrawerChild, downX);
        nativeGestureStarted = false;
        activeNativeGestureView = findNativeGestureView(this, downX, downY);

        recycleVelocityTracker();
        velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(event);
    }

    private boolean isInsideOpenEdge(@Nullable View drawerChild, float x) {
        if (drawerChild == null || isStartDrawerOnLeft(drawerChild)) {
            return x <= openEdgeWidth;
        }
        return x >= getWidth() - openEdgeWidth;
    }

    private boolean isPointOutsideOpenDrawer(@Nullable View drawerChild, float x) {
        if (drawerChild == null) {
            return false;
        }
        int drawerWidth = drawerChild.getWidth();
        if (drawerWidth <= 0) {
            return false;
        }
        float visibleEdge = drawerWidth * drawerProgress;
        if (isStartDrawerOnLeft(drawerChild)) {
            return x > visibleEdge;
        }
        return x < getWidth() - visibleEdge;
    }

    private boolean tryStartDrawerDrag(MotionEvent event) {
        if (!openDragCandidate && !closeDragCandidate) {
            return false;
        }

        float rawDx = event.getX() - downX;
        float directedDx = (activeDrawerChild == null || isStartDrawerOnLeft(activeDrawerChild)) ? rawDx : -rawDx;
        float dy = Math.abs(event.getY() - downY);

        if (openDragCandidate && directedDx > openGestureTriggerDistance && directedDx > dy * HORIZONTAL_ACTIVATION_RATIO) {
            return startDrawerDrag(DRAG_OPEN, event);
        }

        if (closeDragCandidate && directedDx < -touchSlop && Math.abs(directedDx) > dy * HORIZONTAL_ACTIVATION_RATIO) {
            return startDrawerDrag(DRAG_CLOSE, event);
        }

        return false;
    }

    private boolean isVerticalGesture(MotionEvent event) {
        float dx = Math.abs(event.getX() - downX);
        float dy = Math.abs(event.getY() - downY);
        return dy > touchSlop && dy > dx;
    }

    private boolean startDrawerDrag(int dragMode, MotionEvent event) {
        activeDrawerChild = findDrawerChild();
        if (activeDrawerChild == null || activeDrawerChild.getWidth() <= 0) {
            resetTouchTracking();
            return false;
        }

        dragHelper.abort();
        activeDragMode = dragMode;
        tapOutsideDrawerCandidate = false;
        dragStartProgress = drawerProgress;
        setDrawerState(STATE_DRAGGING);
        notifyNativeGestureStarted(event);
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        return true;
    }

    private boolean handleActiveDrawerDrag(MotionEvent event) {
        if (activeDrawerChild == null) {
            resetTouchTracking();
            return false;
        }

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            applyDrawerDragProgress(event);
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            applyDrawerDragProgress(event);
            float velocityX = getXVelocity();
            if (!isStartDrawerOnLeft(activeDrawerChild)) {
                velocityX = -velocityX;
            }
            int dragMode = activeDragMode;
            notifyNativeGestureEnded(event);
            resetTouchTracking();
            settleDrawerDrag(dragMode, action == MotionEvent.ACTION_CANCEL, velocityX);
            return true;
        }

        return true;
    }

    private void applyDrawerDragProgress(MotionEvent event) {
        int drawerWidth = activeDrawerChild.getWidth();
        if (drawerWidth <= 0) {
            return;
        }

        float deltaX = event.getX() - downX;
        if (!isStartDrawerOnLeft(activeDrawerChild)) {
            deltaX = -deltaX;
        }
        float progress = dragStartProgress + deltaX / drawerWidth;
        positionDrawerToProgress(activeDrawerChild, progress);
    }

    private void settleDrawerDrag(int dragMode, boolean cancelled, float velocityX) {
        boolean shouldOpen;
        if (cancelled) {
            shouldOpen = dragMode == DRAG_CLOSE;
        } else if (dragMode == DRAG_OPEN) {
            shouldOpen = drawerProgress >= OPEN_SETTLE_THRESHOLD || velocityX >= settleVelocity;
        } else {
            shouldOpen = drawerProgress >= CLOSE_SETTLE_THRESHOLD && velocityX >= -settleVelocity;
        }

        if (shouldOpen) {
            openDrawer(GravityCompat.START);
        } else {
            closeDrawer(GravityCompat.START);
        }
    }

    private void positionDrawerToProgress(@NonNull View drawerChild, float progress) {
        float clamped = clampProgress(progress);
        if (clamped > 0f) {
            drawerChild.setVisibility(VISIBLE);
        }
        int targetLeft = computeDrawerLeft(drawerChild, clamped);
        int dx = targetLeft - drawerChild.getLeft();
        if (dx != 0) {
            drawerChild.offsetLeftAndRight(dx);
        }
        updateDrawerProgressInternal(drawerChild, clamped);
        if (clamped == 0f) {
            drawerChild.setVisibility(INVISIBLE);
        }
        invalidate();
    }

    private void updateDrawerProgressInternal(@NonNull View drawerChild, float progress) {
        float clamped = clampProgress(progress);
        drawerProgress = clamped;
        if (clamped > 0f && drawerChild.getVisibility() != VISIBLE) {
            drawerChild.setVisibility(VISIBLE);
        } else if (clamped == 0f && drawerChild.getVisibility() != INVISIBLE) {
            drawerChild.setVisibility(INVISIBLE);
        }
        dispatchDrawerSlide(drawerChild, clamped);
        invalidate();
    }

    private void finalizeDrawerSettle() {
        View drawerChild = findDrawerChild();
        if (drawerChild == null) {
            return;
        }
        if (drawerProgress >= DRAWER_OPEN_EPSILON) {
            drawerProgress = 1f;
            dispatchDrawerSlide(drawerChild, 1f);
            dispatchDrawerOpened(drawerChild);
        } else if (drawerProgress <= DRAWER_CLOSED_EPSILON) {
            drawerProgress = 0f;
            drawerChild.setVisibility(INVISIBLE);
            dispatchDrawerSlide(drawerChild, 0f);
            dispatchDrawerClosed(drawerChild);
        }
    }

    private void setDrawerState(int newState) {
        if (drawerState == newState) {
            return;
        }
        drawerState = newState;
        for (DrawerListener listener : listeners) {
            listener.onDrawerStateChanged(newState);
        }
    }

    private void dispatchDrawerSlide(@NonNull View drawerView, float slideOffset) {
        for (DrawerListener listener : listeners) {
            listener.onDrawerSlide(drawerView, slideOffset);
        }
    }

    private void dispatchDrawerOpened(@NonNull View drawerView) {
        if (drawerOpened) {
            return;
        }
        drawerOpened = true;
        for (DrawerListener listener : listeners) {
            listener.onDrawerOpened(drawerView);
        }
    }

    private void dispatchDrawerClosed(@NonNull View drawerView) {
        if (!drawerOpened) {
            return;
        }
        drawerOpened = false;
        for (DrawerListener listener : listeners) {
            listener.onDrawerClosed(drawerView);
        }
    }

    private int computeDrawerLeft(@NonNull View drawerChild, float progress) {
        return computeDrawerLeft(drawerChild, progress, getWidth(), drawerChild.getWidth());
    }

    private int computeDrawerLeft(@NonNull View drawerChild, float progress, int parentWidth, int drawerWidth) {
        if (isStartDrawerOnLeft(drawerChild)) {
            return Math.round((progress - 1f) * drawerWidth);
        }
        return Math.round(parentWidth - progress * drawerWidth);
    }

    private float clampProgress(float progress) {
        return Math.max(0f, Math.min(1f, progress));
    }

    private boolean isDrawerClosed() {
        return drawerProgress <= DRAWER_CLOSED_EPSILON;
    }

    private void notifyNativeGestureStarted(MotionEvent event) {
        if (nativeGestureStarted) {
            return;
        }
        NativeGestureUtil.notifyNativeGestureStarted(getNativeGestureView(), event);
        nativeGestureStarted = true;
    }

    private void notifyNativeGestureEnded(MotionEvent event) {
        if (!nativeGestureStarted) {
            return;
        }
        NativeGestureUtil.notifyNativeGestureEnded(getNativeGestureView(), event);
        nativeGestureStarted = false;
    }

    private View getNativeGestureView() {
        return activeNativeGestureView == null ? this : activeNativeGestureView;
    }

    private void resetTouchTracking() {
        recycleVelocityTracker();
        closeDragCandidate = false;
        openDragCandidate = false;
        tapOutsideDrawerCandidate = false;
        activeDragMode = DRAG_NONE;
        activeDrawerChild = null;
        activeNativeGestureView = null;
        dragStartProgress = 0f;
        nativeGestureStarted = false;
    }

    private float getXVelocity() {
        if (velocityTracker == null) {
            return 0f;
        }
        velocityTracker.computeCurrentVelocity(1000);
        return velocityTracker.getXVelocity();
    }

    private void recycleVelocityTracker() {
        if (velocityTracker == null) {
            return;
        }
        velocityTracker.recycle();
        velocityTracker = null;
    }

    @Nullable
    private View findDrawerChild() {
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View child = getChildAt(i);
            if (isDrawerChild(child)) {
                return child;
            }
        }
        return null;
    }

    @Nullable
    private View findNativeGestureView(View view, float x, float y) {
        if (view instanceof ViewGroup group) {
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != VISIBLE || !isPointInsideChild(child, x, y)) {
                    continue;
                }

                float childX = x - child.getLeft() - child.getTranslationX();
                float childY = y - child.getTop() - child.getTranslationY();
                View nativeGestureView = findNativeGestureView(child, childX, childY);
                if (nativeGestureView != null) {
                    return nativeGestureView;
                }
            }
        }
        return view instanceof RootView ? view : null;
    }

    private boolean isPointInsideChild(View child, float x, float y) {
        float left = child.getLeft() + child.getTranslationX();
        float top = child.getTop() + child.getTranslationY();
        return x >= left && x < left + child.getWidth()
                && y >= top && y < top + child.getHeight();
    }

    @Nullable
    private Activity findActivity() {
        Context context = getContext();
        while (context instanceof ContextWrapper wrapper) {
            if (context instanceof Activity activity) {
                return activity;
            }
            context = wrapper.getBaseContext();
        }
        return null;
    }

    private boolean isDrawerChild(View child) {
        LayoutParams layoutParams = (LayoutParams) child.getLayoutParams();
        int gravity = GravityCompat.getAbsoluteGravity(layoutParams.gravity, getLayoutDirection());
        return (gravity & Gravity.LEFT) == Gravity.LEFT || (gravity & Gravity.RIGHT) == Gravity.RIGHT;
    }

    private boolean isStartDrawerOnLeft(View child) {
        LayoutParams layoutParams = (LayoutParams) child.getLayoutParams();
        int gravity = GravityCompat.getAbsoluteGravity(layoutParams.gravity, getLayoutDirection());
        return (gravity & Gravity.LEFT) == Gravity.LEFT;
    }
}
