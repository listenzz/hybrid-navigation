package com.navigation.androidx;

import com.reactnative.hybridnavigation.R;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

/**
 * Created by Listen on 2018/1/30.
 * fork from https://github.com/Ashok-Varma/BottomNavigation/blob/master/bottom-navigation-bar/src/main/java/com/ashokvarma/bottomnavigation/BottomNavigationBar.java
 */

public class TabBar extends FrameLayout {
    ArrayList<TabBarItem> tabBarItems = new ArrayList<>();
    ArrayList<TabView> tabs = new ArrayList<>();

    private Drawable shadowDrawable = new ColorDrawable(Color.parseColor("#dddddd"));
    private static final int DEFAULT_SELECTED_POSITION = -1;
    private int selectedPosition = DEFAULT_SELECTED_POSITION;
    private OnTabSelectedListener tabSelectedListener;

    private int selectedItemColor;
    private int unselectedItemColor;
    private int barBackgroundColor;
    private int badgeColor;

    private FrameLayout container;
    private LinearLayout tabContainer;

    public TabBar(Context context) {
        this(context, null);
    }

    public TabBar(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public TabBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    public TabBar(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        init(context);
    }

    private void init(Context context) {
        selectedItemColor = AppUtils.fetchContextColor(context, android.R.attr.colorAccent);
        unselectedItemColor = Color.LTGRAY;
        barBackgroundColor = Color.WHITE;
        badgeColor = Color.parseColor("#FF3B30");

        setLayoutParams(new ViewGroup.LayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)));
        LayoutInflater inflater = LayoutInflater.from(getContext());
        View parentView = inflater.inflate(R.layout.nav_tab_bar_container, this, true);
        container = parentView.findViewById(R.id.nav_tab_bar_container);
        tabContainer = parentView.findViewById(R.id.nav_tab_bar_item_container);
        this.setOutlineProvider(ViewOutlineProvider.BOUNDS);
        ViewCompat.setElevation(this, 0);
        setClipToPadding(false);

        ViewCompat.setOnApplyWindowInsetsListener(this, (v, insets) -> {
            Insets systemInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(systemInsets.left, v.getPaddingTop(), systemInsets.right, systemInsets.bottom);
            return insets;
        });
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ViewCompat.requestApplyInsets(this);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (shadowDrawable != null) {
            int height = (int) getContext().getResources().getDisplayMetrics().density;
            shadowDrawable.setBounds(0, 0, getWidth(), height);
            shadowDrawable.draw(canvas);
        }
    }

    public void setShadowDrawable(@Nullable Drawable drawable) {
        shadowDrawable = drawable;
        postInvalidate();
    }

    public void addTabBarItem(TabBarItem item) {
        tabBarItems.add(item);
    }

    public void removeTabBarItem(TabBarItem item) {
        tabBarItems.remove(item);
    }

    @Nullable
    public TabBarItem getTabBarItem(int index) {
        if (index >= 0 && tabBarItems.size() > index) {
            return tabBarItems.get(index);
        }
        return null;
    }

    public void renderTabView(int index) {
        TabView tabView = getTabView(index);
        TabBarItem tabBarItem = getTabBarItem(index);
        if (tabBarItem != null && tabView != null) {
            bindTabWithData(tabBarItem, tabView, this);
            tabView.initialise();
            post(() -> relayoutTabs(resolveAvailableWidth(), true));
        }
    }

    public void renderAllTabView() {
        for (int i = 0; i < tabs.size(); i++) {
            renderTabView(i);
        }
    }

    private static int parseColorSafe(@Nullable String color, int fallback) {
        if (color == null || color.isEmpty()) {
            return fallback;
        }
        try {
            return Color.parseColor(color);
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    public TabBar setSelectedItemColor(@ColorRes int color) {
        this.selectedItemColor = ContextCompat.getColor(getContext(), color);
        return this;
    }

    public TabBar setSelectedItemColor(@NonNull String color) {
        this.selectedItemColor = parseColorSafe(color, this.selectedItemColor);
        return this;
    }

    public TabBar setUnselectedItemColor(@ColorRes int color) {
        this.unselectedItemColor = ContextCompat.getColor(getContext(), color);
        return this;
    }

    public TabBar setUnselectedItemColor(@NonNull String color) {
        this.unselectedItemColor = parseColorSafe(color, this.unselectedItemColor);
        return this;
    }

    public TabBar setBadgeColor(@ColorRes int color) {
        this.badgeColor = ContextCompat.getColor(getContext(), color);
        return this;
    }

    public TabBar setBadgeColor(String color) {
        this.badgeColor = parseColorSafe(color, this.badgeColor);
        return this;
    }

    public TabBar setBarBackgroundColor(@ColorRes int backgroundColor) {
        this.barBackgroundColor = ContextCompat.getColor(getContext(), backgroundColor);
        return this;
    }

    public TabBar setBarBackgroundColor(String backgroundColorCode) {
        this.barBackgroundColor = parseColorSafe(backgroundColorCode, this.barBackgroundColor);
        return this;
    }

    public void initialise(int firstSelectedPosition) {
        selectedPosition = DEFAULT_SELECTED_POSITION;
        tabs.clear();
        tabContainer.removeAllViews();
        setBackgroundColor(barBackgroundColor);

        if (!tabBarItems.isEmpty()) {
            int availableWidth = resolveAvailableWidth();
            int itemWidth = getTabWidth(getContext(), availableWidth, tabBarItems.size());

            for (TabBarItem currentItem : tabBarItems) {
                TabView tab = new TabView(getContext());
                setupTab(tab, currentItem, itemWidth);
            }
            if (firstSelectedPosition >= 0 && tabs.size() > firstSelectedPosition) {
                selectTabInternal(firstSelectedPosition, false);
            } else if (!tabs.isEmpty()) {
                selectTabInternal(0, false);
            }

            // Re-layout with the actual measured width to keep tab width stable after
            // orientation / split-screen / multi-window size changes.
            post(() -> relayoutTabs(resolveAvailableWidth(), true));
        }
    }

    public void destroy() {
        tabSelectedListener = null;
        for (TabView tab : tabs) {
            tab.nextIconLoadGeneration();
        }
        tabs.clear();
        if (tabContainer != null) {
            tabContainer.removeAllViews();
        }
    }

    public TabBar setTabSelectedListener(OnTabSelectedListener tabSelectedListener) {
        this.tabSelectedListener = tabSelectedListener;
        return this;
    }

    public void selectTab(int newPosition) {
        selectTab(newPosition, true);
    }

    public void selectTab(int newPosition, boolean callListener) {
        selectTabInternal(newPosition, callListener);
    }

    public TabView getTabView(int index) {
        if (index >= 0 && tabs.size() > index) {
            return tabs.get(index);
        }
        return null;
    }

    private void setupTab(TabView tab, TabBarItem currentItem, int itemWidth) {
        tab.setTabWidth(itemWidth);
        tab.setPosition(tabBarItems.indexOf(currentItem));

        tab.setOnClickListener(v -> {
            TabView tabView = (TabView) v;
            selectTabInternal(tabView.getPosition(), true);
        });

        tabs.add(tab);

        bindTabWithData(currentItem, tab, this);

        tab.initialise();

        tabContainer.addView(tab);
    }

    private void selectTabInternal(int newPosition, boolean callListener) {
        if (newPosition < 0 || newPosition >= tabs.size()) {
            return;
        }

        int oldPosition = selectedPosition;
        if (selectedPosition != newPosition) {
            if (selectedPosition != DEFAULT_SELECTED_POSITION) {
                tabs.get(selectedPosition).unSelect();
            }
            tabs.get(newPosition).select();
            selectedPosition = newPosition;
        }

        if (callListener) {
            sendListenerCall(oldPosition, newPosition);
        }
    }

    private void sendListenerCall(int oldPosition, int newPosition) {
        if (tabSelectedListener != null) {
            if (oldPosition == newPosition) {
                tabSelectedListener.onTabReselected(newPosition);
            } else {
                tabSelectedListener.onTabSelected(newPosition);
                if (oldPosition != DEFAULT_SELECTED_POSITION) {
                    tabSelectedListener.onTabUnselected(oldPosition);
                }
            }
        }
    }

    public int getCurrentSelectedPosition() {
        return selectedPosition;
    }

    public interface OnTabSelectedListener {

        void onTabSelected(int position);

        void onTabUnselected(int position);

        void onTabReselected(int position);
    }

    static int getTabWidth(Context context, int screenWidth, int noOfTabs) {
        int maxWidth = (int) context.getResources().getDimension(R.dimen.nav_tab_item_min_width);
        int itemWidth = screenWidth / noOfTabs;
        if (itemWidth > maxWidth) {
            itemWidth = maxWidth;
        }
        return itemWidth;
    }

    private int resolveAvailableWidth() {
        int availableWidth = getWidth();
        if (availableWidth <= 0) {
            availableWidth = getMeasuredWidth();
        }
        if (availableWidth <= 0 && getParent() instanceof View) {
            availableWidth = ((View) getParent()).getWidth();
        }
        if (availableWidth <= 0) {
            availableWidth = tabContainer.getWidth();
        }
        if (availableWidth <= 0) {
            availableWidth = AppUtils.getScreenWidth(getContext());
        }
        return Math.max(0, availableWidth - getPaddingLeft() - getPaddingRight());
    }

    private int resolveMeasuredWidth(int widthMeasureSpec) {
        if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            return 0;
        }
        return Math.max(0, MeasureSpec.getSize(widthMeasureSpec) - getPaddingLeft() - getPaddingRight());
    }

    private void relayoutTabs(int availableWidth, boolean requestLayout) {
        if (availableWidth <= 0 || tabs.isEmpty() || tabBarItems.isEmpty()) {
            return;
        }

        int itemWidth = getTabWidth(getContext(), availableWidth, tabBarItems.size());
        boolean changed = false;
        for (TabView tab : tabs) {
            ViewGroup.LayoutParams params = tab.getLayoutParams();
            if (params == null || params.width != itemWidth) {
                if (requestLayout || params == null) {
                    tab.setTabWidth(itemWidth);
                } else {
                    params.width = itemWidth;
                }
                changed = true;
            }
        }
        if (changed && requestLayout) {
            tabContainer.requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int measuredWidth = resolveMeasuredWidth(widthMeasureSpec);
        if (measuredWidth > 0) {
            relayoutTabs(measuredWidth, false);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        int actualWidth = Math.max(0, getMeasuredWidth() - getPaddingLeft() - getPaddingRight());
        if (actualWidth > 0 && actualWidth != measuredWidth) {
            relayoutTabs(actualWidth, false);
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && w != oldw) {
            relayoutTabs(Math.max(0, w - getPaddingLeft() - getPaddingRight()), true);
        }
    }

    static void bindTabWithData(TabBarItem tabBarItem, TabView tab, TabBar tabBar) {

        Context context = tabBar.getContext();
        int loadGeneration = tab.nextIconLoadGeneration();
        WeakReference<TabView> tabRef = new WeakReference<>(tab);
        tab.setLabel(tabBarItem.title);

        tab.setSelectedColor(tabBar.selectedItemColor);
        tab.setUnselectedColor(tabBar.unselectedItemColor);

        if (tabBarItem.iconRes > 0) {
            tab.setIcon(ContextCompat.getDrawable(context, tabBarItem.iconRes));
        } else if (tabBarItem.iconUri != null) {
            Drawable syncIcon = DrawableUtils.fromUri(context, tabBarItem.iconUri);
            tab.setIcon(syncIcon);
            if (syncIcon == null && DrawableUtils.isRemoteUri(tabBarItem.iconUri)) {
                DrawableUtils.loadFromUri(context, tabBarItem.iconUri, drawable -> {
                    TabView target = tabRef.get();
                    if (drawable != null && target != null && target.getParent() != null && target.getIconLoadGeneration() == loadGeneration) {
                        target.setIcon(drawable);
                        target.initialise();
                    }
                });
            }
        } else {
            tab.setIcon(null);
        }

        if (tabBarItem.unselectedIconRes > 0) {
            tab.setUnselectedIcon(ContextCompat.getDrawable(context, tabBarItem.unselectedIconRes));
        } else if (tabBarItem.unselectedIconUri != null) {
            Drawable syncUnselected = DrawableUtils.fromUri(context, tabBarItem.unselectedIconUri);
            tab.setUnselectedIcon(syncUnselected);
            if (syncUnselected == null && DrawableUtils.isRemoteUri(tabBarItem.unselectedIconUri)) {
                DrawableUtils.loadFromUri(context, tabBarItem.unselectedIconUri, drawable -> {
                    TabView target = tabRef.get();
                    if (drawable != null && target != null && target.getParent() != null && target.getIconLoadGeneration() == loadGeneration) {
                        target.setUnselectedIcon(drawable);
                        target.initialise();
                    }
                });
            }
        } else {
            tab.setUnselectedIcon(null);
        }

        tab.setBadgeColor(tabBar.badgeColor);
        tab.setBadgeText(tabBarItem.badgeText);
        tab.setShowDotBadge(tabBarItem.showDotBadge);
    }
}
