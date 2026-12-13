package com.gppilot.api.dto;

import java.util.List;

public class ApiErrorBody
{
	public String error;
	public List<Detail> details;

	public static class Detail
	{
		public String path;
		public String message;
	}
}
