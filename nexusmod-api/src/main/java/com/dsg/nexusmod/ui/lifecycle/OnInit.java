package com.dsg.nexusmod.ui.lifecycle;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;


/**
 * Marca o método chamado quando um controller é inicializado pela primeira vez.
 *
 * <p>O host/infraestrutura de ciclo de vida ({@code LifecycleDispatcher}) varre
 * reflexivamente os métodos anotados dos objetos criados por
 * {@link com.dsg.nexusmod.ui.ScreenDefinition} e
 * {@link com.dsg.nexusmod.ui.SidePanelDefinition} e invoca o método anotado no
 * momento adequado. O método pode receber ou não parâmetros, conforme o
 * despachante. A anotação não possui elementos e é retida em runtime.</p>
 *
 * @see OnChange
 * @see OnHide
 * @see OnDispose
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnInit {
}
