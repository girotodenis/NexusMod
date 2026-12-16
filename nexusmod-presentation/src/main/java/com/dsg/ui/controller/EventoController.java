package com.dsg.ui.controller;

import com.dsg.nexusmod.controller.Controller;

public class EventoController<E extends Controller> {
	
	private E controllerAlvo;

	public EventoController(E controllerAlvo) {
		this.controllerAlvo = controllerAlvo;
	}
	
	public E target() {
		return controllerAlvo;
	}
	
}
