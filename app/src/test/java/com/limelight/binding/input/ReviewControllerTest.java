package com.limelight.binding.input;

import android.util.SparseArray;
import com.limelight.nvstream.NvConnection;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.streaming.StreamMouseButtons;
import java.lang.reflect.Field;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ReviewControllerTest {
 private final ControllerHandler h=mock(ControllerHandler.class,CALLS_REAL_METHODS);
 private final NvConnection conn=mock(NvConnection.class);
 private final ControllerHandler.InputDeviceContext base=h.new InputDeviceContext();
 private final ControllerHandler.UsbDeviceContext usb=h.new UsbDeviceContext();
 private void field(String key,Object val)throws Exception {
     Field f=ControllerHandler.class.getDeclaredField(key);
     f.setAccessible(true);
     f.set(h,val);
 }
 private void init() throws Exception {
     field("conn",conn);
     field("mouseButtons",new StreamMouseButtons(conn));
     var prefs=new PreferenceConfiguration();
     prefs.multiController=false;
     field("prefConfig",prefs);
     field("onScreenControllerEnabled",true);
     field("defaultContext",base);
     field("inputDeviceContexts",mock(SparseArray.class));
     var list=mock(SparseArray.class);
     when(list.size()).thenReturn(1);
     when(list.valueAt(0)).thenReturn(usb);
     field("usbDeviceContexts",list);
     usb.assignedControllerNumber=base.assignedControllerNumber=true;
 }
 @Test public void virtualPadRemovalPreservesPhysicalPlayerOne() throws Exception {
     init();
     var prefs = new PreferenceConfiguration();
     prefs.multiController = true;
     field("prefConfig",prefs);
     field("initialControllers",(short)1);
     h.setOnScreenControllerEnabled(false);
     verifyNoInteractions(conn);
     field("initialControllers",(short)0);
     h.setOnScreenControllerEnabled(true);
     h.setOnScreenControllerEnabled(false);
     verify(conn).sendControllerInput((short)0,(short)0,0,(byte)0,(byte)0,(short)0,(short)0,(short)0,(short)0);
 }
 @Test public void neutralizeUsbOnSuspend() throws Exception {
     init();
     usb.inputMap=16;
     h.setStreamInputSuspended(true);
     h.setStreamInputSuspended(false);
     h.reportOscState(0,(short)0,(short)0,(short)0,(short)0,(byte)0,(byte)0);
     Object[] args=mockingDetails(conn).getInvocations().stream().filter(inv -> inv.getMethod().getName().equals("sendControllerInput")).reduce((a,b)->b).get().getArguments();
     assertEquals("USB state leaked through virtual controller after menu",0,args[2]);
 }
 @Test public void largestAxisShouldWin() throws Exception {
     init();
     usb.leftStickX=8192;
     h.reportOscState(0,(short)20000,(short)0,(short)0,(short)0,(byte)0,(byte)0);
     Object[] args=mockingDetails(conn).getInvocations().stream().filter(inv -> inv.getMethod().getName().equals("sendControllerInput")).findFirst().get().getArguments();
     assertEquals((short)20000,args[5]);
 }
 @Test public void fullTriggerShouldWin() throws Exception {
     init();
     usb.leftTrigger=(byte)0x80;
     h.reportOscState(0,(short)0,(short)0,(short)0,(short)0,(byte)0xff,(byte)0);
     Object[] args=mockingDetails(conn).getInvocations().stream().filter(inv -> inv.getMethod().getName().equals("sendControllerInput")).findFirst().get().getArguments();
     assertEquals(255,Byte.toUnsignedInt((byte)args[3]));
 }
}
