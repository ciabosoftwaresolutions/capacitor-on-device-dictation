package com.ciabosoftwaresolutions.dictation;

import com.getcapacitor.Logger;

public class OnDeviceDictation {

    public String echo(String value) {
        Logger.info("Echo", value);
        return value;
    }
}
