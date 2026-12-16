package com.dsg.nexusmod.ui.lifecycle;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;


/**
 * Marca o método chamado quando o controller é exibido novamente.
 *
 * <p>Invocado pelo despachante de ciclo de vida sempre que a tela/painel já
 * inicializado volta a ficar visível, permitindo atualizar dados. O método pode
 * receber ou não parâmetros, conforme o despachante; a anotação não possui
 * elementos e é retida em runtime.</p>
 *
 * @see OnInit
 * @see OnHide
 * @see OnDispose
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface OnChange {
}
