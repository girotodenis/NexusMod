package com.dsg.nexusmod.ui.lifecycle;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import com.dsg.nexusmod.controller.ControllerRoot;

/**
 * Marca o método chamado quando um controller é inicializado pela primeira vez.
 * O método pode receber um {@link ControllerRoot} ou não receber parâmetros.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnInit {
}
