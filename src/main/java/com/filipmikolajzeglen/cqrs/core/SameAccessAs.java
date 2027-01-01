package com.filipmikolajzeglen.cqrs.core;

import java.lang.annotation.*;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface SameAccessAs {
   Class<? extends Operation> value();
}
