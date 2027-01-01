package com.filipmikolajzeglen.cqrs.core;

import java.lang.annotation.*;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Grants {
   Class<? extends Operation>[] operations() default {};
   Class<? extends AccessGroup>[] groups() default {};
}
