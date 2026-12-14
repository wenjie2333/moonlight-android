package com.limelight.grid;

import com.limelight.PcView;
import java.util.Comparator;

public class PcGridAdapter extends GenericGridAdapter<PcView.ComputerObject> {
    public void addComputer(PcView.ComputerObject computer) {
        itemList.add(computer);
        itemList.sort(Comparator.comparing(entry -> entry.details.name, String.CASE_INSENSITIVE_ORDER));
    }

    public void removeComputer(PcView.ComputerObject computer) {
        itemList.remove(computer);
    }
}
