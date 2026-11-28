-keepclassmembers class androidx.drawerlayout.widget.DrawerLayout {
    androidx.customview.widget.ViewDragHelper mLeftDragger;
    float getDrawerViewOffset(android.view.View);
    void moveDrawerToOffset(android.view.View, float);
}

-keepclassmembers class androidx.customview.widget.ViewDragHelper {
    int mEdgeSize;
}

-keepclassmembers class * implements com.facebook.react.interfaces.fabric.ReactSurface {
    public void updateInitProps(android.os.Bundle);
}

-keep class * implements com.navigation.androidx.TabBarProvider {
    public <init>();
}
