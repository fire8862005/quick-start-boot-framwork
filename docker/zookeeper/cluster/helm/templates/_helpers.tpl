{{- define "quick-zookeeper.name" -}}quick-zookeeper-cluster{{- end -}}
{{- define "quick-zookeeper.fullname" -}}{{ printf "%s-%s" .Release.Name (include "quick-zookeeper.name" .) | trunc 63 | trimSuffix "-" }}{{- end -}}
{{- define "quick-zookeeper.labels" -}}
app.kubernetes.io/name: {{ include "quick-zookeeper.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end -}}
