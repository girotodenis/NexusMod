package com.dsg.nexusmod.controller;

/**
 * Contrato mínimo de uma tela/controller fornecida por um plugin. O tipo de
 * retorno não é vinculado a Swing: o plugin pode devolver seu próprio
 * componente de UI e o host (presentation) faz a adaptação.
 */
public interface ControllerContent<T> extends Controller {

	T getPanel();
}
