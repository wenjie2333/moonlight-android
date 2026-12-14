package com.limelight.grid;

import android.database.DataSetObservable;
import java.util.ArrayList;

// Compose observes list changes without inflating Android grid item views.
public abstract class GenericGridAdapter<T> extends DataSetObservable {
    final ArrayList<T> itemList = new ArrayList<>();

    public int getCount() {
        return itemList.size();
    }

    public T getItem(int index) {
        return itemList.get(index);
    }
}
